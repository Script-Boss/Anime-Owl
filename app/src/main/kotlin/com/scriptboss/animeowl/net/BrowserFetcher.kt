package com.scriptboss.animeowl.net

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import com.scriptboss.animeowl.core.BlockedException
import com.scriptboss.animeowl.core.ChallengeSolver
import com.scriptboss.animeowl.core.FetchException
import com.scriptboss.animeowl.core.Load
import com.scriptboss.animeowl.core.Matcher
import com.scriptboss.animeowl.core.Page
import com.scriptboss.animeowl.core.PageSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume

/**
 * Loads a page in a hidden web view, waits for the site's scripts to draw the results,
 * then hands back the finished HTML. Cookies are shared with the rest of the app.
 */
class BrowserFetcher(
    context: Context,
    private val userAgent: String,
    private val solver: ChallengeSolver,
    private val limitMs: () -> Long,
) : PageSource {
    private val app = context.applicationContext
    private val gate = Semaphore(3)
    private val pool = ArrayDeque<WebView>() // touched on the main thread only

    private class Render(val html: String, val url: String, val blocked: Boolean)

    override suspend fun get(url: String, load: Load, expect: String): Page {
        val r = gate.withPermit { renderOnce(url, expect) }
        if (r.blocked) {
            val shown = solver.solve(url) ?: throw BlockedException()
            val again = gate.withPermit { renderOnce(url, expect) }
            return if (!again.blocked && again.html.isNotBlank()) Page(again.html, again.url.ifBlank { url })
            else Page(shown, url)
        }
        if (r.html.length < 200) throw FetchException("The page did not load")
        return Page(r.html, r.url.ifBlank { url })
    }

    suspend fun clearData() = withContext(Dispatchers.Main) {
        pool.forEach {
            it.clearCache(true)
            it.clearHistory()
        }
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun create(): WebView = WebView(app).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.userAgentString = userAgent
        settings.blockNetworkImage = true
        runCatching { CookieManager.getInstance().setAcceptThirdPartyCookies(this, true) }
        webViewClient = WebViewClient()
        layout(0, 0, 1080, 2000)
    }

    private suspend fun renderOnce(url: String, expect: String): Render {
        val wv = withContext(Dispatchers.Main) { pool.removeLastOrNull() ?: create() }
        try {
            return withContext(Dispatchers.Main) { drive(wv, url, expect) }
        } finally {
            withContext(NonCancellable + Dispatchers.Main) {
                wv.stopLoading()
                wv.loadUrl("about:blank")
                pool.addLast(wv)
            }
        }
    }

    private suspend fun drive(wv: WebView, url: String, expect: String): Render {
        val tokens = JSONArray(Matcher.tokens(expect)).toString()
        val probe = "(function(t){var n=0;var as=document.querySelectorAll('a[href]');" +
            "for(var i=0;i<as.length;i++){var a=as[i];var im=a.querySelector('img');" +
            "var s=((a.getAttribute('title')||'')+' '+a.textContent+' '+(im?im.alt:'')+' '+a.getAttribute('href')).toLowerCase();" +
            "var ok=true;for(var j=0;j<t.length;j++){if(s.indexOf(t[j])<0){ok=false;break}}if(ok)n++}" +
            "return JSON.stringify({n:n,t:document.title,l:document.documentElement.outerHTML.length,u:location.href})})($tokens)"

        wv.loadUrl(url)
        val limit = (limitMs() - 1500).coerceAtLeast(6000)
        val t0 = SystemClock.elapsedRealtime()
        var lastN = -1
        var lastL = -1
        var stable = 0
        var blocked = false
        while (SystemClock.elapsedRealtime() - t0 < limit) {
            delay(600)
            val raw = wv.eval(probe) ?: continue
            val o = try {
                JSONObject(JSONTokener(raw).nextValue() as String)
            } catch (e: Exception) {
                continue
            }
            if (o.optString("u") == "about:blank") continue
            val title = o.optString("t").lowercase()
            blocked = blockedTitles.any { title.contains(it) }
            if (blocked) {
                stable = 0
                continue
            }
            val n = o.optInt("n")
            val l = o.optInt("l")
            if (n == lastN && l == lastL) stable++ else stable = 0
            lastN = n
            lastL = l
            val elapsed = SystemClock.elapsedRealtime() - t0
            if (n > 0 && stable >= 2) break
            if (n == 0 && stable >= 6 && elapsed > 5000) break
        }
        val html = decode(wv.eval("document.documentElement.outerHTML"))
        return Render(html, wv.url.orEmpty(), blocked)
    }

    private fun decode(raw: String?): String {
        if (raw == null) return ""
        return try {
            JSONTokener(raw).nextValue() as? String ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    private companion object {
        val blockedTitles = listOf("just a moment", "attention required", "checking your browser", "ddos-guard", "security check")
    }
}

private suspend fun WebView.eval(js: String): String? = suspendCancellableCoroutine { c ->
    evaluateJavascript(js) { r -> if (c.isActive) c.resume(r) }
}
