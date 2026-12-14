package com.scriptboss.animeowl.core

import java.net.URI

/** Text helpers: pull season/episode numbers out of titles and URLs and match names. */
object Matcher {
    private val nonWord = Regex("[^\\p{L}\\p{N}]+")

    private val seasonRes = listOf(
        Regex("""\bseason (\d{1,2})\b"""),
        Regex("""\b(\d{1,2})(?:st|nd|rd|th) season\b"""),
        Regex("""\bs(\d{1,2})(?:e\d{1,4})?\b"""),
    )

    private val episodeRes = listOf(
        Regex("""\bepisode (\d{1,4})\b"""),
        Regex("""\bs\d{1,2}e(\d{1,4})\b"""),
        Regex("""\bep (\d{1,4})\b"""),
        Regex("""\bep(\d{1,4})\b"""),
        Regex("""\be(\d{1,4})\b"""),
    )

    fun norm(s: String): String = s.lowercase().replace(nonWord, " ").trim()

    fun tokens(s: String): List<String> = norm(s).split(' ').filter { it.isNotEmpty() }

    fun pathOf(url: String): String = try {
        URI(url).path.orEmpty()
    } catch (_: Exception) {
        url.substringAfter("://", url).substringAfter('/', "").let { "/$it" }
    }

    private fun first(res: List<Regex>, text: String): Int? {
        val n = norm(text)
        for (r in res) {
            val v = r.find(n)?.groupValues?.get(1)?.toIntOrNull()
            if (v != null) return v
        }
        return null
    }

    fun seasonOf(title: String, url: String): Int? =
        first(seasonRes, title) ?: first(seasonRes, pathOf(url))

    fun episodeOf(title: String, url: String): Int? =
        first(episodeRes, title) ?: first(episodeRes, pathOf(url))

    /** Every word of [name] must start a word in the title or URL path. */
    fun nameMatches(title: String, url: String, name: String): Boolean {
        val wanted = tokens(name)
        if (wanted.isEmpty()) return true
        val hay = tokens(title) + tokens(pathOf(url))
        return wanted.all { w -> hay.any { it.startsWith(w) } }
    }

    fun seasonOk(hitSeason: Int?, wanted: Int?): Boolean =
        wanted == null || hitSeason == wanted || (hitSeason == null && wanted == 1)

    /** Higher is better. */
    fun rank(hit: Hit, name: String): Int {
        val t = norm(hit.title)
        val n = norm(name)
        var score = 0
        if (t == n) score += 1000
        if (t.startsWith(n)) score += 500
        if (t.contains(n)) score += 200
        score -= t.length.coerceAtMost(150)
        return score
    }
}
