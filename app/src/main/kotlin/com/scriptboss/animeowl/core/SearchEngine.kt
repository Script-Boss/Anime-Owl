package com.scriptboss.animeowl.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Searches every site and filters by the three boxes:
 *  - name only            -> all seasons, all episodes
 *  - name + season        -> that season, all episodes
 *  - name + season + ep.  -> that episode
 */
class SearchEngine(
    private val pages: PageSource,
    private val allowBrowser: () -> Boolean = { true },
    private val limitMs: () -> Long = { 30_000L },
) {
    /** Sites in "auto" mode that turned out to need the in-app browser. */
    private val browserSites: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun search(sites: List<Site>, q: Query): Flow<SiteResult> = channelFlow {
        val gate = Semaphore(4)
        for (s in sites) {
            launch {
                gate.withPermit {
                    val r = withTimeoutOrNull(limitMs()) { searchSite(s, q) }
                        ?: SiteResult(s, emptyList(), "Timed out")
                    send(r)
                }
            }
        }
    }

    private fun passes(h: Hit, q: Query): Boolean =
        Matcher.seasonOk(h.season, q.season) &&
            (q.episode == null || h.episode == null || h.episode == q.episode)

    private fun extract(site: Site, page: Page, name: String): List<Hit> =
        Extractor.hits(page.html, page.finalUrl, site, name)

    /** Loads [url] the way the site is set up, falling back to the in-app browser when allowed. */
    private suspend fun <T> loadWith(site: Site, url: String, expect: String, parse: (Page) -> List<T>): List<T> {
        var mode = Load.of(site.load)
        if (mode == Load.AUTO && site.id in browserSites) mode = Load.BROWSER
        if (mode != Load.BROWSER) {
            try {
                val r = parse(pages.get(url, Load.DIRECT))
                if (r.isNotEmpty() || mode == Load.DIRECT || !allowBrowser()) return r
            } catch (e: CancellationException) {
                throw e
            } catch (e: FetchException) {
                if (mode == Load.DIRECT || !allowBrowser()) throw e
            }
        }
        val r = parse(pages.get(url, Load.BROWSER, expect))
        if (r.isNotEmpty() && Load.of(site.load) == Load.AUTO) browserSites += site.id
        return r
    }

    suspend fun searchSite(site: Site, q: Query): SiteResult {
        val variants = buildList {
            add(q.name)
            if (q.season != null) add("${q.name} season ${q.season}")
            if (q.episode != null) {
                add(if (q.season != null) "${q.name} season ${q.season} episode ${q.episode}" else "${q.name} episode ${q.episode}")
            }
        }
        var found: List<Hit> = emptyList()
        var error: String? = null
        for (v in variants) {
            try {
                val hits = loadWith(site, Scanner.fill(site.searchUrl, v), q.name) { extract(site, it, q.name) }
                    .filter { passes(it, q) }
                if (hits.isNotEmpty()) {
                    found = hits
                    break
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Failed"
                break
            }
        }

        if (found.isNotEmpty() && q.episode != null) {
            val direct = found.filter { it.episode == q.episode }
            val series = found.filter { it.episode == null }.take(2)
            val expanded = series.flatMap { expand(site, it, q) }
            val eps = (direct + expanded).distinctBy { it.url }
            found = if (eps.isNotEmpty()) eps else series
        }

        val sorted = found.distinctBy { it.url }
            .sortedByDescending { Matcher.rank(it, q.name) }
            .take(60)
        return SiteResult(site, sorted, if (sorted.isEmpty()) error else null)
    }

    /** Opens a series page and picks out the link to the wanted episode. */
    private suspend fun expand(site: Site, series: Hit, q: Query): List<Hit> {
        val ep = q.episode ?: return emptyList()
        return try {
            loadWith(site, series.url, q.name) { page ->
                val seriesPath = Matcher.pathOf(series.url).trimEnd('/')
                Extractor.links(page.html, page.finalUrl).mapNotNull { l ->
                    if (l.url == series.url) return@mapNotNull null
                    val e = Matcher.episodeOf(l.title, l.url)
                    val s = Matcher.seasonOf(l.title, l.url)
                    val related = Matcher.pathOf(l.url).startsWith(seriesPath) ||
                        Matcher.nameMatches(l.title, l.url, q.name)
                    if (e == ep && related && Matcher.seasonOk(s ?: series.season, q.season)) {
                        Hit(
                            title = "${series.title} · Episode $ep",
                            url = l.url,
                            thumb = l.thumb ?: series.thumb,
                            siteId = series.siteId,
                            siteName = series.siteName,
                            season = s ?: series.season,
                            episode = ep,
                        )
                    } else null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }
}
