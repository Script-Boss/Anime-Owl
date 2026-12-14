package com.scriptboss.animeowl.core

/** A configured anime site. [searchUrl] holds a `{q}` placeholder for the query. */
data class Site(
    val id: String,
    val name: String,
    val baseUrl: String,
    val searchUrl: String,
    val enabled: Boolean = true,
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

class FetchException(message: String) : Exception(message)

/** Anything that can load a page. Implemented by the HTTP [Fetcher]. */
interface PageSource {
    suspend fun get(url: String): Page
}
