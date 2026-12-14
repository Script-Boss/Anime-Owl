package com.scriptboss.animeowl.core

/**
 * A configured anime site. [searchUrl] holds `{q}` (search text), `{q+}` (words+with+plus)
 * or `{q-}` (words-with-dashes). [load] is "auto", "direct" or "browser".
 * [type] says how the answer is read. The selectors are optional; when [rowSel] is empty the results are detected automatically.
 */
data class Site(
    val id: String,
    val name: String,
    val baseUrl: String,
    val searchUrl: String,
    val enabled: Boolean = true,
    val adult: Boolean = false,
    val load: String = "auto",
    val rowSel: String = "",
    val titleSel: String = "",
    val linkSel: String = "",
    val imgSel: String = "",
    /** "html", "json", "rss" or "browser" (a page that needs scripts, always loaded in the in-app browser). */
    val type: String = "html",
)

data class Hit(
    val title: String,
    val url: String,
    val thumb: String?,
    val siteId: String,
    val siteName: String,
    val season: Int?,
    val episode: Int?,
)

data class Query(val name: String, val season: Int?, val episode: Int?)

data class SiteResult(val site: Site, val hits: List<Hit>, val error: String? = null)

class Page(val html: String, val finalUrl: String)

open class FetchException(message: String) : Exception(message)

class BlockedException : FetchException("Blocked by bot protection")

enum class Load {
    AUTO, DIRECT, BROWSER;

    companion object {
        fun of(s: String): Load = when (s.lowercase()) {
            "direct" -> DIRECT
            "browser" -> BROWSER
            else -> AUTO
        }
    }
}

/**
 * Anything that can load a page. [expect] is the search text the page should show once it has
 * finished rendering (only used by the in-app browser, to know when results have appeared).
 */
interface PageSource {
    suspend fun get(url: String, load: Load = Load.AUTO, expect: String = ""): Page
}

/** Picks the plain HTTP client or the in-app browser. */
class Router(private val direct: PageSource, private val browser: PageSource) : PageSource {
    override suspend fun get(url: String, load: Load, expect: String): Page = when (load) {
        Load.BROWSER -> browser.get(url, load, expect)
        Load.DIRECT -> direct.get(url, load, expect)
        Load.AUTO -> try {
            direct.get(url, load, expect)
        } catch (e: FetchException) {
            browser.get(url, load, expect)
        }
    }
}
