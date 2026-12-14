package com.scriptboss.animeowl

import android.app.Application
import android.webkit.WebSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.ImageLoader
import com.scriptboss.animeowl.core.FetchException
import com.scriptboss.animeowl.core.Fetcher
import com.scriptboss.animeowl.core.Hit
import com.scriptboss.animeowl.core.Matcher
import com.scriptboss.animeowl.core.Query
import com.scriptboss.animeowl.core.Router
import com.scriptboss.animeowl.core.Scanner
import com.scriptboss.animeowl.core.SearchEngine
import com.scriptboss.animeowl.core.Site
import com.scriptboss.animeowl.data.Bookmark
import com.scriptboss.animeowl.data.Defaults
import com.scriptboss.animeowl.data.Store
import com.scriptboss.animeowl.net.BrowserFetcher
import com.scriptboss.animeowl.net.WebChallengeSolver
import com.scriptboss.animeowl.net.WebCookieJar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

data class SiteStatus(val loading: Boolean, val count: Int = 0, val error: String? = null)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    val userAgent: String = try {
        // Present as the regular mobile browser rather than an embedded view.
        WebSettings.getDefaultUserAgent(app).replace("; wv)", ")").replace(Regex("Version/\\d+\\.\\d+ "), "")
    } catch (e: Exception) {
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
    }
    val solver = WebChallengeSolver()

    private val client = OkHttpClient.Builder()
        .cookieJar(WebCookieJar())
        .followRedirects(true)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val r = chain.request()
            chain.proceed(
                if (r.header("User-Agent") == null) r.newBuilder().header("User-Agent", userAgent).build() else r
            )
        }
        .build()

    // ---- settings (declared before the engine, which reads them) ----
    var amoled by mutableStateOf(store.amoled)
        private set
    var accent by mutableIntStateOf(store.accent)
        private set
    var theme by mutableStateOf(store.theme)
        private set
    var show18 by mutableStateOf(store.show18)
        private set
    var sort by mutableStateOf(store.sort)
        private set
    var timeLimit by mutableIntStateOf(store.timeLimit)
        private set
    var useBrowser by mutableStateOf(store.useBrowser)
        private set

    fun updateAmoled(v: Boolean) { amoled = v; store.amoled = v }
    fun updateAccent(i: Int) { accent = i; store.accent = i }
    fun updateTheme(v: String) { theme = v; store.theme = v }
    fun updateShow18(v: Boolean) { show18 = v; store.show18 = v; filterSite = null }
    fun updateSort(v: String) { sort = v; store.sort = v }
    fun updateTimeLimit(v: Int) { timeLimit = v; store.timeLimit = v }
    fun updateUseBrowser(v: Boolean) { useBrowser = v; store.useBrowser = v }

    private val direct = Fetcher(client, null)
    private val browser = BrowserFetcher(app, userAgent, solver) { timeLimit * 1000L }
    private val router = Router(direct, browser)
    private val engine = SearchEngine(router, { useBrowser }, { timeLimit * 1000L })
    private val scanner = Scanner(router) { useBrowser }
    val imageLoader: ImageLoader = ImageLoader.Builder(app).okHttpClient(client).crossfade(120).allowRgb565(true).build()

    fun clearBrowserData() {
        viewModelScope.launch { browser.clearData() }
    }

    // ---- sites ----
    var sites by mutableStateOf(store.loadSites())
        private set

    /** Sites that are switched on and allowed by the 18+ setting. */
    val activeSites: List<Site> get() = sites.filter { it.enabled && (!it.adult || show18) }
    val visibleSites: List<Site> get() = sites.filter { !it.adult || show18 }

    private fun persistSites(list: List<Site>) {
        sites = list
        store.saveSites(list)
    }

    fun saveSite(site: Site, replaceId: String?) {
        val old = replaceId ?: site.id
        val idx = sites.indexOfFirst { it.id == old }
        persistSites(
            if (idx >= 0) sites.toMutableList().also { it[idx] = site }
            else sites.filter { it.id != site.id } + site
        )
    }

    fun removeSite(id: String) = persistSites(sites.filter { it.id != id })

    fun toggleSite(id: String) = persistSites(sites.map { if (it.id == id) it.copy(enabled = !it.enabled) else it })

    fun addMissingDefaults(): Int {
        val missing = Defaults.sites.filter { d -> sites.none { it.id == d.id } }
        if (missing.isNotEmpty()) persistSites(sites + missing)
        return missing.size
    }

    fun resetSites() = persistSites(Defaults.sites)

    // ---- testing a site from the editor ----
    class TestResult(val count: Int, val ms: Long, val titles: List<String>, val error: String?)

    var testing by mutableStateOf(false)
        private set
    var testResult by mutableStateOf<TestResult?>(null)
        private set
    private var testJob: Job? = null

    fun test(site: Site, word: String) {
        if (testing) return
        testing = true
        testResult = null
        testJob = viewModelScope.launch {
            val t0 = android.os.SystemClock.elapsedRealtime()
            val r = try {
                withContext(Dispatchers.Default) {
                    withTimeoutOrNull(timeLimit * 1000L) { engine.searchSite(site, Query(word.trim(), null, null)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val ms = android.os.SystemClock.elapsedRealtime() - t0
            testResult = when {
                r == null -> TestResult(0, ms, emptyList(), "Timed out")
                r.hits.isEmpty() -> TestResult(0, ms, emptyList(), r.error ?: "No results found for \"$word\"")
                else -> TestResult(r.hits.size, ms, r.hits.take(5).map { it.title }, null)
            }
            testing = false
        }
    }

    fun clearTest() { testJob?.cancel(); testing = false; testResult = null }

    // ---- scanning (Quick setup) ----
    var scanning by mutableStateOf(false)
        private set
    var scanStatus by mutableStateOf<String?>(null)
        private set
    var scanError by mutableStateOf<String?>(null)
        private set
    private var scanJob: Job? = null

    fun scan(domain: String, word: String, onDone: (Site) -> Unit) {
        if (scanning) return
        scanning = true
        scanError = null
        scanStatus = "Starting…"
        scanJob = viewModelScope.launch {
            try {
                val site = scanner.scan(domain, word) { scanStatus = it }
                onDone(site)
                scanStatus = "Found it. Check the fields below, then tap the tick."
            } catch (e: CancellationException) {
                throw e
            } catch (e: FetchException) {
                scanError = e.message ?: "Failed"
                scanStatus = null
            } catch (e: Exception) {
                scanError = "Failed: ${e.message}"
                scanStatus = null
            } finally {
                scanning = false
            }
        }
    }

    fun cancelScan() { scanJob?.cancel() }

    fun resetScanMessages() { scanError = null; scanStatus = null }

    // ---- bookmarks ----
    var bookmarks by mutableStateOf(store.loadBookmarks())
        private set

    fun isBookmarked(url: String) = bookmarks.any { it.url == url }

    fun toggleBookmark(h: Hit) {
        bookmarks = if (isBookmarked(h.url)) bookmarks.filter { it.url != h.url }
        else listOf(Bookmark(h.title, h.url, h.thumb, h.siteName)) + bookmarks
        store.saveBookmarks(bookmarks)
    }

    fun removeBookmark(url: String) {
        bookmarks = bookmarks.filter { it.url != url }
        store.saveBookmarks(bookmarks)
    }

    // ---- search ----
    var name by mutableStateOf("")
    var season by mutableStateOf("")
    var episode by mutableStateOf("")
    var results by mutableStateOf<List<Hit>>(emptyList())
        private set
    var statuses by mutableStateOf<Map<String, SiteStatus>>(emptyMap())
        private set
    var filterSite by mutableStateOf<String?>(null)
    var searching by mutableStateOf(false)
        private set
    var hasSearched by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    private var searchJob: Job? = null

    private fun sorted(list: List<Hit>, n: String): List<Hit> =
        if (sort == "az") list.sortedBy { it.title.lowercase() }
        else list.sortedByDescending { Matcher.rank(it, n) }

    fun search() {
        val n = name.trim()
        if (n.isEmpty()) { message = "Enter an anime name"; return }
        val active = activeSites
        if (active.isEmpty()) { message = "Add or enable a site first"; return }
        searchJob?.cancel()
        message = null
        hasSearched = true
        results = emptyList()
        filterSite = null
        statuses = active.associate { it.id to SiteStatus(loading = true) }
        searching = true
        val q = Query(n, season.toIntOrNull(), episode.toIntOrNull())
        searchJob = viewModelScope.launch {
            engine.search(active, q).collect { r ->
                statuses = statuses + (r.site.id to SiteStatus(false, r.hits.size, r.error))
                results = sorted(results + r.hits, n)
            }
            searching = false
        }
    }
}
