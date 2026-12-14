package com.scriptboss.animeowl.net

import com.scriptboss.animeowl.core.ChallengeSolver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

class ChallengeRequest(val url: String) {
    val result = CompletableDeferred<String?>()
}

/** Asks the UI to show a web view for a blocked page; one at a time. */
class WebChallengeSolver : ChallengeSolver {
    val pending = MutableStateFlow<ChallengeRequest?>(null)
    private val lock = Mutex()

    override suspend fun solve(url: String): String? = lock.withLock {
        val req = ChallengeRequest(url)
        pending.value = req
        try {
            withTimeoutOrNull(150_000) { req.result.await() }
        } finally {
            pending.value = null
        }
    }
}
