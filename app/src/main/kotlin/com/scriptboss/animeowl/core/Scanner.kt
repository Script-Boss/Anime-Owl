package com.scriptboss.animeowl.core

import kotlinx.coroutines.CancellationException
import org.jsoup.Jsoup
import java.net.URI
import java.net.URLEncoder

/** Finds a site's search by itself, from just its address. */
class Scanner(
    private val pages: PageSource,
    private val allowBrowser: () -> Boolean = { true },
) {

    companion object {
        private const val DEFAULT_PROBE = "naruto"

        private val generic = listOf(
            "/search?keyword={q+}",
            "/search?q={q+}",
            "/?s={q+}",
            "/search/{q}",
            "/search?query={q+}",
            "/catalog?search={q+}",
            "/?search={q+}",
            "/search.html?keyword={q+}",
            "/search?s={q+}",
            "/filter?keyword={q+}",
            "/?q={q+}",
            "/browse?q={q+}",
            "/index.php?do=search&subaction=search&story={q+}",
        )

        private val queryNames = setOf("q", "s", "keyword", "query", "search", "k", "kw", "term", "title", "name", "story", "keywords")

        fun hasPlaceholder(t: String) = t.contains("{q}") || t.contains("{q+}") || t.contains("{q-}")

        /** Fills `{q}`, `{q+}` and `{q-}` in a search address. */
        fun fill(template: String, query: String): String {
            val words = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            val enc = URLEncoder.encode(query.trim(), "UTF-8")
            val plus = words.joinToString("+") { URLEncoder.encode(it, "UTF-8") }
            val dash = words.joinToString("-") { URLEncoder.encode(it.lowercase(), "UTF-8") }
            val i = template.indexOf("{q}")
            val inQuery = template.indexOf('?').let { it in 0 until i }
            return template
                .replace("{q+}", plus)
                .replace("{q-}", dash)
                .replace("{q}", if (inQuery) enc else enc.replace("+", "%20"))
        }

        fun originOf(url: String): String {
            val u = URI(url)
            val port = if (u.port > 0) ":${u.port}" else ""
            return "${u.scheme}://${u.host}$port"
        }

        fun nameFromHost(host: String): String = host.removePrefix("www.")
    }

    /** @throws FetchException with a short human-readable reason. */
    suspend fun scan(input: String, word: String = "", onStatus: (String) -> Unit = {}): Site {
        var raw = input.trim().trimEnd('/')
        if (raw.isEmpty()) throw FetchException("Enter the site's address")
        if (!raw.contains("://")) raw = "https://$raw"
        val origin = try {
            originOf(raw)
        } catch (e: Exception) {
            throw FetchException("That doesn't look like a website address")
        }
        val probe = word.trim().ifEmpty { DEFAULT_PROBE }

        onStatus("Opening the site…")
        val home = pages.get("$origin/", Load.AUTO)
        val base = originOf(home.finalUrl)
        val host = Extractor.hostOf(base)
        val homeLinks = Extractor.links(home.html, home.finalUrl).map { it.url }.toSet()

        val candidates = LinkedHashSet<String>()
        candidates += formTemplates(home.html, home.finalUrl, base)
        generic.forEach { candidates += base + it }
        val list = candidates.toList()

        suspend fun count(tpl: String, load: Load, checkHome: Boolean): Int = try {
            val page = pages.get(fill(tpl, probe), load, probe)
            val all = Extractor.links(page.html, page.finalUrl).map { it.url }.toSet()
            if (checkHome && all.isNotEmpty() && similarity(all, homeLinks) > 0.9) 0
            else Extractor.hits(page.html, page.finalUrl, Site("probe", "", base, tpl), probe).size
        } catch (e: CancellationException) {
            throw e
        } catch (e: FetchException) {
            0
        }

        var best: Pair<String, Int>? = null
        onStatus("Looking for the search…")
        for (tpl in list.take(16)) {
            val c = count(tpl, Load.DIRECT, true)
            if (c >= 3) { best = tpl to c; break }
            if (c > 0 && (best == null || c > best.second)) best = tpl to c
        }
        var load = "auto"
        if (best == null && allowBrowser()) {
            load = "browser"
            val tries = list.take(8)
            for ((i, tpl) in tries.withIndex()) {
                onStatus("Trying the in-app browser (${i + 1}/${tries.size})…")
                val c = count(tpl, Load.BROWSER, false)
                if (c >= 3) { best = tpl to c; break }
                if (c > 0 && (best == null || c > best.second)) best = tpl to c
            }
        }
        val chosen = best?.first ?: throw FetchException(
            "Couldn't find this site's search. Enter its search address by hand, with {q} where the title goes."
        )
        return Site(id = host, name = nameFromHost(host), baseUrl = base, searchUrl = chosen, load = load)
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
            out += "$action$sep${enc(param)}={q+}$hidden"
        }
        return out
    }
}
