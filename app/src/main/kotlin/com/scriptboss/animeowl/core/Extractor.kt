package com.scriptboss.animeowl.core

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URI

/** Turns any HTML page into a list of titled links, then filters them for a query. */
object Extractor {
    class Link(val title: String, val url: String, val thumb: String?)

    private val skipPath = Regex(
        "(?i)/(genre|genres|tag|tags|category|categories|page|login|register|signin|signup|contact|dmca|" +
            "privacy|terms|faq|az-list|a-z|schedule|user|profile|forum|discord|about|feed|wp-admin|wp-login|cdn-cgi)(/|$)"
    )
    private val junkText = Regex(
        "(?i)^(next|prev|previous|more|read more|watch|watch now|play|home|login|register|sign in|sign up|»|«|›|‹|\\d+)$"
    )
    private val bgUrl = Regex("""url\(\s*['"]?([^'")]+)['"]?\s*\)""")
    private val noise = "script,style,noscript,nav,footer,form,select,[role=navigation]," +
        ".menu,.navbar,.pagination,.breadcrumb,.breadcrumbs,#menu,#nav"

    fun hostOf(url: String): String = try {
        URI(url).host.orEmpty().lowercase().removePrefix("www.")
    } catch (_: Exception) {
        ""
    }

    fun registrable(host: String): String {
        val p = host.split('.')
        if (p.size <= 2) return host
        val sld = setOf("co", "com", "org", "net", "gov", "ac", "edu")
        return if (p.last().length == 2 && p[p.size - 2] in sld) p.takeLast(3).joinToString(".")
        else p.takeLast(2).joinToString(".")
    }

    private fun abs(base: String, ref: String): String? {
        val r = ref.trim()
        if (r.isEmpty() || r.startsWith("data:")) return null
        return try {
            URI(base).resolve(r.replace(" ", "%20")).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun thumbOf(a: Element, pageUrl: String): String? {
        val img = a.selectFirst("img")
        if (img != null) {
            for (k in listOf("data-src", "data-lazy-src", "data-original", "data-lazy", "src")) {
                val v = img.attr(k)
                if (v.isNotBlank() && !v.startsWith("data:")) return abs(pageUrl, v)
            }
        }
        for (el in listOf(a) + a.select("[style*=url]")) {
            val m = bgUrl.find(el.attr("style")) ?: continue
            return abs(pageUrl, m.groupValues[1])
        }
        for (k in listOf("data-bg", "data-background", "data-src")) {
            val v = a.attr(k)
            if (v.isNotBlank()) return abs(pageUrl, v)
        }
        return null
    }

    private fun clean(s: String) = s.replace(Regex("\\s+"), " ").trim().take(200)

    private fun titleOf(a: Element): String {
        val cands = ArrayList<String>()
        cands += a.attr("title")
        a.selectFirst("h1,h2,h3,h4,h5,h6,.title,.name,.film-name,.dynamic-name,.entry-title,.anime-title")
            ?.let { cands += it.text() }
        cands += a.ownText()
        cands += a.text()
        a.selectFirst("img[alt]")?.let { cands += it.attr("alt") }
        return cands.map(::clean).firstOrNull { it.length >= 2 && !junkText.matches(it) }.orEmpty()
    }

    /** All same-site content links on a page with a usable title. */
    fun links(html: String, pageUrl: String): List<Link> {
        val doc = Jsoup.parse(html, pageUrl)
        doc.select(noise).remove()
        val pageReg = registrable(hostOf(pageUrl))
        val titles = LinkedHashMap<String, String>()
        val thumbs = HashMap<String, String>()
        for (a in doc.select("a[href]")) {
            val href = a.attr("href")
            if (href.startsWith("#") || href.startsWith("javascript:") || href.startsWith("mailto:")) continue
            val u = (abs(pageUrl, href) ?: continue).substringBefore('#')
            if (!u.startsWith("http")) continue
            if (registrable(hostOf(u)) != pageReg) continue
            val path = Matcher.pathOf(u)
            if (path.length <= 1 || skipPath.containsMatchIn(path)) continue
            if (u.contains("page=") || u == pageUrl) continue
            thumbOf(a, pageUrl)?.let { thumbs.putIfAbsent(u, it) }
            val title = titleOf(a)
            if (title.isEmpty()) continue
            val prev = titles[u]
            if (prev == null || title.length > prev.length) titles[u] = title
        }
        return titles.map { (u, t) -> Link(t, u, thumbs[u]) }
    }

    /** Uses the site's own CSS selectors instead of automatic detection. */
    fun hitsBySelectors(html: String, pageUrl: String, site: Site, name: String): List<Hit> {
        val doc = Jsoup.parse(html, pageUrl)
        val out = LinkedHashMap<String, Hit>()
        val rows = try { doc.select(site.rowSel) } catch (e: Exception) { return emptyList() }
        for (row in rows) {
            val a = try {
                if (site.linkSel.isBlank()) (if (row.`is`("a[href]")) row else row.selectFirst("a[href]"))
                else row.selectFirst(site.linkSel)
            } catch (e: Exception) { null } ?: continue
            val url = (abs(pageUrl, a.attr("href")) ?: continue).substringBefore('#')
            val titleEl = try {
                if (site.titleSel.isBlank()) null else row.selectFirst(site.titleSel)
            } catch (e: Exception) { null }
            val title = clean(titleEl?.text().orEmpty()).ifEmpty { titleOf(a) }.ifEmpty { clean(row.text()) }
            if (title.length < 2 || !Matcher.nameMatches(title, url, name)) continue
            val imgEl = try {
                if (site.imgSel.isBlank()) row.selectFirst("img") else row.selectFirst(site.imgSel)
            } catch (e: Exception) { null }
            var thumb: String? = null
            if (imgEl != null) {
                for (k in listOf("data-src", "data-lazy-src", "data-original", "src")) {
                    val v = imgEl.attr(k)
                    if (v.isNotBlank() && !v.startsWith("data:")) { thumb = abs(pageUrl, v); break }
                }
            }
            out.putIfAbsent(
                url,
                Hit(title, url, thumb, site.id, site.name, Matcher.seasonOf(title, url), Matcher.episodeOf(title, url)),
            )
        }
        return out.values.toList()
    }

    fun hits(html: String, pageUrl: String, site: Site, name: String): List<Hit> =
        if (site.rowSel.isNotBlank()) hitsBySelectors(html, pageUrl, site, name)
        else links(html, pageUrl)
            .filter { Matcher.nameMatches(it.title, it.url, name) }
            .map {
                Hit(
                    title = it.title,
                    url = it.url,
                    thumb = it.thumb,
                    siteId = site.id,
                    siteName = site.name,
                    season = Matcher.seasonOf(it.title, it.url),
                    episode = Matcher.episodeOf(it.title, it.url),
                )
            }
}
