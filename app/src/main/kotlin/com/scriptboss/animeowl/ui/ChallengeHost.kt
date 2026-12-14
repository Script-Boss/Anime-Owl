package com.scriptboss.animeowl.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.scriptboss.animeowl.net.ChallengeRequest
import com.scriptboss.animeowl.net.WebChallengeSolver
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONTokener
import kotlin.coroutines.resume

private val blockedTitles = listOf("just a moment", "attention required", "checking your browser", "ddos-guard", "security check")

private suspend fun WebView.eval(js: String): String? = suspendCancellableCoroutine { c ->
    evaluateJavascript(js) { r -> if (c.isActive) c.resume(r) }
}

/**
 * Shows a web view when a site's bot check blocks a plain request. The check usually passes by
 * itself in a second or two; the cookies it sets are stored and reused for later searches.
 */
@Composable
fun ChallengeHost(solver: WebChallengeSolver, userAgent: String) {
    val req by solver.pending.collectAsState()
    val current = req ?: return
    ChallengeDialog(current, userAgent)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ChallengeDialog(req: ChallengeRequest, userAgent: String) {
    var web by remember(req) { mutableStateOf<WebView?>(null) }

    LaunchedEffect(req) {
        var waited = 0L
        while (isActive && !req.result.isCompleted) {
            delay(700)
            waited += 700
            val wv = web ?: continue
            val raw = wv.eval("(function(){return document.title+'\\u0001'+document.documentElement.outerHTML})()") ?: continue
            val text = try {
                JSONTokener(raw).nextValue() as? String
            } catch (e: Exception) {
                null
            } ?: continue
            val title = text.substringBefore('\u0001').lowercase()
            val html = text.substringAfter('\u0001', "")
            val clear = blockedTitles.none { title.contains(it) } && html.length > 1500
            if (clear && waited >= 1400) {
                req.result.complete(html)
                break
            }
        }
    }

    Dialog(
        onDismissRequest = { req.result.complete(null) },
        properties = DialogProperties(usesPlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 36.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Checking ${req.url.substringAfter("://").substringBefore('/')}…",
                        modifier = Modifier.weight(1f),
                        fontSize = 15.sp,
                    )
                    TextButton(onClick = { req.result.complete(null) }) { Text("Cancel") }
                }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.userAgentString = userAgent
                            runCatching { CookieManager.getInstance().setAcceptThirdPartyCookies(this, true) }
                            webViewClient = WebViewClient()
                            loadUrl(req.url)
                            web = this
                        }
                    },
                    onRelease = { it.stopLoading(); it.destroy() },
                )
            }
        }
    }
}
