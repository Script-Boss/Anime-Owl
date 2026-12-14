package com.scriptboss.animeowl.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Opens a page in a real browser view so a bot check can pass. Returns the final HTML, or null. */
interface ChallengeSolver {
    suspend fun solve(url: String): String?
}

class Fetcher(
    private val client: OkHttpClient,
    private val solver: ChallengeSolver?,
) : PageSource {

    private class Raw(val code: Int, val body: String, val finalUrl: String, val challenge: Boolean)

    override suspend fun get(url: String, load: Load, expect: String): Page {
        val first = request(url)
        if (first.challenge) {
            val solved = solver?.solve(url) ?: throw BlockedException()
            // Cookies are now stored; try a plain request again, else use what the browser view saw.
            val again = runCatching { request(url) }.getOrNull()
            if (again != null && !again.challenge && again.code < 400) return Page(again.body, again.finalUrl)
            return Page(solved, url)
        }
        if (first.code >= 400) throw FetchException("HTTP ${first.code}")
        return Page(first.body, first.finalUrl)
    }

    private suspend fun request(url: String): Raw {
        val req = try {
            Request.Builder().url(url)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,application/json;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
        } catch (e: IllegalArgumentException) {
            throw FetchException("Bad address")
        }
        val resp = try {
            client.newCall(req).await()
        } catch (e: IOException) {
            throw FetchException(e.message ?: "Network error")
        }
        return withContext(Dispatchers.IO) {
            resp.use { r ->
                val body = try {
                    r.peekBody(3L * 1024 * 1024).string()
                } catch (e: IOException) {
                    ""
                }
                Raw(r.code, body, r.request.url.toString(), isChallenge(r, body))
            }
        }
    }

    companion object {
        private val markers = listOf(
            "just a moment", "cf-chl", "challenge-platform/h/", "attention required", "checking your browser",
            "ddos-guard", "verifying you are human", "enable javascript and cookies to continue", "_cf_chl_opt",
        )
        private val titleBlock = Regex(
            "<title>\\s*(just a moment|attention required|checking your browser|ddos-guard|security check)",
            RegexOption.IGNORE_CASE,
        )

        fun isChallenge(r: Response, body: String): Boolean {
            val lower = body.lowercase()
            if (titleBlock.containsMatchIn(lower)) return true
            val mitigated = r.header("cf-mitigated") != null
            val server = r.header("server").orEmpty().lowercase()
            val blocked = r.code == 403 || r.code == 429 || r.code == 503
            return blocked && (mitigated || server.contains("ddos-guard") || markers.any { lower.contains(it) })
        }
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { c ->
    c.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (c.isActive) c.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            if (c.isActive) c.resume(response) else response.close()
        }
    })
}
