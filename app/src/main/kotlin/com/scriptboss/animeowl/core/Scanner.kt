package com.scriptboss.animeowl.core

import org.jsoup.Jsoup
import java.net.URI
import java.net.URLEncoder

/** Adds a site from just its domain: finds the search page automatically. */
class Scanner(private val pages: PageSource) {

    companion object {
        private const val PROBE = "naruto"

        private val generic = listOf(
            "/?s={q}",
            "/search?keyword={q}",
            "/search?q={q}",
            "/search/{q}",
            "/?search={q}",
            "/search?query={q}",
            "/search.html?keyword={q}",
            "/search?s={q}",
            "/?q={q}",
            "/filter?keyword={q}",
            "/browse?q={q}",
            "/catalog?search={q}",
            "/index.php?do=search&subaction=search&story={q}",
        )

        private val queryNames = setOf("q", "s", "keyword", "query", "search", "k", "kw", "term", "title", "name", "story", "keywords")

        /** Fills `{q}` in a template. Spaces become `+` in a query string and `%20` in a path. */
        fun fill(template: String, query: String): String {
            val enc = URLEncoder.encode(query, "UTF-8")
            val i = template.indexOf("{q}")
            val inQuery = template.indexOf('?').let { it in 0 until i }
            return template.replace("{q}", if (inQuery) enc else enc.replace("+", "%20"))
        }

        fun originOf(url: String): String {
            val u = URI(url)
            val port = if (u.port > 0) ":${u.port}" else ""
            return "${u.scheme}://${u.host}$port"
        }

        fun nameFromHost(host: String): String {
            val parts = host.removePrefix("www.").split('.')
            val label = if (parts.size >= 2) parts[parts.size - 2] else parts[0]
            return label.replaceFirstChar { it.uppercase() }
        }
    }

    /** @throws FetchException with a short human-readable reason. */
    suspend fun scan(input: String, customSearch: String? = null): Site {
        var raw = input.trim().trimEnd('/')
        if (raw.isEmpty()) throw FetchException("Enter a domain")
        if (!raw.contains("://")) raw = "https://$raw"
        val origin = try {
            originOf(raw)
        } catch (e: Exception) {
            throw FetchException("That doesn't look like a domain")
        }

        val home = pages.get("$origin/")
        val base = originOf(home.finalUrl)
        val host = Extractor.hostOf(base)
        val homeLinks = Extractor.links(home.html, home.finalUrl).map { it.url }.toSet()

        val candidates = LinkedHashSet<String>()
        customSearch?.trim()?.takeIf { it.isNotEmpty() }?.let {
            if (!it.contains("{q}")) throw FetchException("Custom search URL must contain {q}")
            candidates += if (it.startsWith("http")) it else base + (if (it.startsWith("/")) it else "/$it")
        }
        candidates += formTemplates(home.html, home.finalUrl, base)
        generic.forEach { candidates += base + it }

        var best: Pair<String, Int>? = null
        for (tpl in candidates.take(16)) {
            val count = try {
                val page = pages.get(fill(tpl, PROBE))
                val all = Extractor.links(page.html, page.finalUrl).map { it.url }.toSet()
                if (all.isNotEmpty() && similarity(all, homeLinks) > 0.9) 0
                else Extractor.hits(page.html, page.finalUrl, Site("probe", "", base, tpl), PROBE).size
            } catch (e: FetchException) {
                0
            }
            if (count >= 3) { best = tpl to count; break }
            if (count > 0 && (best == null || count > best.second)) best = tpl to count
        }
        val chosen = best?.first ?: throw FetchException(
            "Couldn't find this site's search. Open Advanced and enter its search URL with {q}."
        )
        return Site(id = host, name = nameFromHost(host), baseUrl = base, searchUrl = chosen)
    }

    private fun similarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        return a.intersect(b).size.toDouble() / a.union(b).size
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun formTemplates(html: String, pageUrl: String, base: String): List<String> {
        val doc = Jsoup.parse(html, pageUrl)
        val out = ArrayList<String>()
        for (form in doc.select("form")) {
            if (form.attr("method").equals("post", ignoreCase = true)) continue
            val input = form.select("input").firstOrNull {
                val type = it.attr("type").lowercase()
                (type == "search" || type == "text" || type.isEmpty()) &&
                    (type == "search" || it.attr("name").lowercase() in queryNames ||
                        it.attr("placeholder").contains("search", ignoreCase = true))
            } ?: continue
            val param = input.attr("name")
            if (param.isBlank()) continue
            val action = form.absUrl("action").ifBlank { "$base/" }
            val hidden = form.select("input[type=hidden][name]")
                .joinToString("") { "&${enc(it.attr("name"))}=${enc(it.attr("value"))}" }
            val sep = if (action.contains('?')) "&" else "?"
            out += "$action$sep${enc(param)}={q}$hidden"
        }
        return out
    }
}
