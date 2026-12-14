package com.scriptboss.animeowl.net

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
import java.io.ByteArrayInputStream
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

    init {
        // Warm one view shortly after start so the first search doesn't pay for creating it.
        Handler(Looper.getMainLooper()).postDelayed({ if (pool.isEmpty()) pool.addLast(create()) }, 1500)
    }

    override suspend fun get(url: String, load: Load, expect: String): Page {
        val r = gate.withPermit { renderOnce(url, expect) }
        if (r.blocked) {
            val shown = solver.solve(url) ?: throw BlockedException()
            val again = gate.withPermit { renderOnce(url, expect) }
            return if (!again.blocked && again.html.isNotBlank()) Page(again.html, again.url.ifBlank { url })
            else Page(shown, url)
        }
        if (r.html.length < 60) throw FetchException("The page did not load")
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
        settings.mediaPlaybackRequiresUserGesture = true
        settings.setSupportZoom(false)
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (request.isForMainFrame) return null
                val u = request.url
                val path = u.path.orEmpty().lowercase()
                val host = u.host.orEmpty().lowercase()
                if (host.endsWith("cloudflare.com")) return null
                if (skipExt.any { path.endsWith(it) } || skipHosts.any { host.contains(it) }) {
                    return WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                }
                return null
            }
        }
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
        // Cheap check: how many links mention the search words, and how many links there are in all.
        val probe = "(function(t){var n=0;var as=document.querySelectorAll('a[href]');" +
            "for(var i=0;i<as.length;i++){var a=as[i];var im=a.querySelector('img');" +
            "var s=((a.getAttribute('title')||'')+' '+a.textContent+' '+(im?im.alt:'')+' '+a.getAttribute('href')).toLowerCase();" +
            "var ok=true;for(var j=0;j<t.length;j++){if(s.indexOf(t[j])<0){ok=false;break}}if(ok)n++}" +
            "return JSON.stringify({n:n,a:as.length,t:document.title,r:document.readyState,u:location.href})})($tokens)"

        wv.loadUrl(url)
        val limit = (limitMs() - 1500).coerceIn(6000, 16000)
        val t0 = SystemClock.elapsedRealtime()
        var lastN = -1
        var lastA = -1
        var stable = 0
        var blocked = false
        delay(350)
        while (SystemClock.elapsedRealtime() - t0 < limit) {
            val raw = wv.eval(probe)
            val o = try {
                JSONObject(JSONTokener(raw ?: "").nextValue() as String)
            } catch (e: Exception) {
                null
            }
            if (o == null || o.optString("u") == "about:blank") {
                delay(250)
                continue
            }
            val title = o.optString("t").lowercase()
            blocked = blockedTitles.any { title.contains(it) }
            if (blocked) {
                stable = 0
                delay(400)
                continue
            }
            val n = o.optInt("n")
            val a = o.optInt("a")
            val ready = o.optString("r") == "complete"
            if (n == lastN && a == lastA) stable++ else stable = 0
            lastN = n
            lastA = a
            val elapsed = SystemClock.elapsedRealtime() - t0
            // Results showed up and have stopped changing.
            if (n > 0 && stable >= 2) break
            // Nothing matched and the page has been quiet for a while.
            if (n == 0 && ready && stable >= 12 && elapsed > 3500) break
            delay(250)
        }
        val html = decode(wv.eval(slim))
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
        /** The page's markup without scripts, styles and other weight, so it is quick to hand over and parse. */
        const val slim = "(function(){var d=document.documentElement.cloneNode(true);" +
            "var r=d.querySelectorAll('script,style,noscript,svg,iframe,link,meta,video,audio,canvas');" +
            "for(var i=0;i<r.length;i++){r[i].remove()}return d.outerHTML})()"
        val skipExt = listOf(".png", ".jpg", ".jpeg", ".gif", ".webp", ".avif", ".svg", ".ico", ".woff", ".woff2", ".ttf", ".otf", ".mp4", ".webm", ".mp3", ".m3u8", ".ts")
        val skipHosts = listOf(
            "doubleclick", "googlesyndication", "google-analytics", "googletagmanager", "googleadservices", "adsterra",
            "popads", "propellerads", "exoclick", "juicyads", "histats", "clarity.ms", "hotjar", "mc.yandex",
            "facebook.net", "onesignal", "adnxs", "taboola", "outbrain", "cloudflareinsights",
        )
        val blockedTitles = listOf("just a moment", "attention required", "checking your browser", "ddos-guard", "security check")
    }
}

private suspend fun WebView.eval(js: String): String? = suspendCancellableCoroutine { c ->
    evaluateJavascript(js) { r -> if (c.isActive) c.resume(r) }
}
