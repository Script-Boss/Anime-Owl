package com.scriptboss.animeowl.core

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.net.URI

/** Reads search answers that come as JSON or RSS instead of a web page. */
object Feeds {
    private val titleKeys = listOf("title", "name", "english", "romaji", "userPreferred", "en", "label")
    private val linkKeys = listOf("url", "link", "href", "permalink")
    private val imgKeys = listOf("image", "poster", "cover", "thumbnail", "thumb", "img", "picture", "poster_path")

    private fun abs(base: String, ref: String): String? {
        val r = ref.trim()
        if (r.isEmpty() || r.startsWith("data:")) return null
        return try {
            URI(base).resolve(r.replace(" ", "%20")).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun hit(site: Site, title: String, url: String, thumb: String?, name: String): Hit? {
        if (title.length < 2 || !Matcher.nameMatches(title, url, name)) return null
        return Hit(title, url, thumb, site.id, site.name, Matcher.seasonOf(title, url), Matcher.episodeOf(title, url))
    }

    // ---------------------------------------------------------------- JSON

    private fun at(node: Any?, path: String): Any? {
        var cur = node
        for (part in path.split('.').filter { it.isNotBlank() }) {
            val c = cur
            cur = when (c) {
                is JSONObject -> c.opt(part)
                is JSONArray -> part.toIntOrNull()?.let { c.opt(it) } ?: (c.opt(0) as? JSONObject)?.opt(part)
                else -> null
            } ?: return null
        }
        return if (cur == JSONObject.NULL) null else cur
    }

    private fun text(v: Any?): String? = when (v) {
        is String -> v.trim().ifEmpty { null }
        is Number -> v.toString()
        is JSONObject -> listOf("english", "userPreferred", "romaji", "en", "title", "native", "url", "large", "medium", "original")
            .firstNotNullOfOrNull { k -> text(v.opt(k)) }
        else -> null
    }

    private fun firstArray(root: Any?, depth: Int = 0): JSONArray? {
        if (depth > 4) return null
        if (root is JSONArray) {
            if (root.length() > 0 && root.opt(0) is JSONObject) return root
            for (i in 0 until minOf(root.length(), 3)) firstArray(root.opt(i), depth + 1)?.let { return it }
            return null
        }
        if (root is JSONObject) {
            val keys = root.keys().asSequence().toList()
            for (k in keys) if (root.opt(k) is JSONArray) firstArray(root.opt(k), depth + 1)?.let { return it }
            for (k in keys) if (root.opt(k) is JSONObject) firstArray(root.opt(k), depth + 1)?.let { return it }
        }
        return null
    }

    private fun template(t: String, o: JSONObject): String? {
        var missing = false
        val out = Regex("\\{([^}]+)}").replace(t) { m ->
            text(at(o, m.groupValues[1])) ?: run { missing = true; "" }
        }
        return if (missing) null else out
    }

    fun json(body: String, site: Site, name: String): List<Hit> {
        val raw = if (body.trimStart().startsWith("<")) Jsoup.parse(body).text() else body
        val root = try { JSONTokener(raw).nextValue() } catch (_: Exception) { return emptyList() }
        val rows = (if (site.rowSel.isNotBlank()) at(root, site.rowSel) as? JSONArray else null)
            ?: firstArray(root) ?: return emptyList()
        val out = LinkedHashMap<String, Hit>()
        for (i in 0 until rows.length()) {
            val o = rows.optJSONObject(i) ?: continue
            val title = (if (site.titleSel.isNotBlank()) text(at(o, site.titleSel)) else null)
                ?: titleKeys.firstNotNullOfOrNull { text(o.opt(it)) } ?: continue
            val rawLink = when {
                site.linkSel.contains('{') -> template(site.linkSel, o)
                site.linkSel.isNotBlank() -> text(at(o, site.linkSel))
                else -> linkKeys.firstNotNullOfOrNull { text(o.opt(it)) }
            } ?: continue
            val url = abs(site.baseUrl + "/", rawLink)?.substringBefore('#') ?: continue
            val img = (if (site.imgSel.isNotBlank()) text(at(o, site.imgSel)) else null)
                ?: imgKeys.firstNotNullOfOrNull { text(o.opt(it)) }
            val thumb = img?.let { abs(site.baseUrl + "/", it) }
            hit(site, title, url, thumb, name)?.let { out.putIfAbsent(url, it) }
        }
        return out.values.toList()
    }

    // ---------------------------------------------------------------- RSS / Atom

    /** `css` or `css@attr`. An empty selector reads the row itself. */
    private fun pick(row: Element, sel: String): String? {
        if (sel.isBlank()) return null
        val css = sel.substringBefore('@').trim()
        val attr = if (sel.contains('@')) sel.substringAfter('@').trim() else ""
        val el = try { if (css.isEmpty()) row else row.selectFirst(css) } catch (_: Exception) { null } ?: return null
        val v = if (attr.isNotEmpty()) el.attr(attr) else el.text()
        return v.trim().ifEmpty { null }
    }

    fun rss(body: String, site: Site, name: String): List<Hit> {
        val doc = Jsoup.parse(body, "", Parser.xmlParser())
        val rows = try { doc.select(site.rowSel.ifBlank { "item, entry" }) } catch (_: Exception) { return emptyList() }
        val out = LinkedHashMap<String, Hit>()
        for (row in rows) {
            val title = pick(row, site.titleSel) ?: row.selectFirst("title")?.text()?.trim().orEmpty()
            val link = pick(row, site.linkSel)
                ?: row.selectFirst("link")?.let { it.attr("href").ifBlank { it.text() } }?.trim()?.ifEmpty { null }
                ?: row.selectFirst("guid")?.text()?.trim()?.takeIf { it.startsWith("http") }
                ?: continue
            val url = abs(site.baseUrl + "/", link)?.substringBefore('#') ?: continue
            val img = pick(row, site.imgSel)
                ?: row.selectFirst("enclosure[url]")?.attr("url")
                ?: row.getElementsByTag("media:thumbnail").firstOrNull()?.attr("url")
                ?: row.getElementsByTag("media:content").firstOrNull()?.attr("url")
                ?: row.selectFirst("description, summary, content")?.let { Jsoup.parse(it.text()).selectFirst("img")?.attr("src") }
            hit(site, title, url, img?.let { abs(site.baseUrl + "/", it) }, name)?.let { out.putIfAbsent(url, it) }
        }
        return out.values.toList()
    }
}
