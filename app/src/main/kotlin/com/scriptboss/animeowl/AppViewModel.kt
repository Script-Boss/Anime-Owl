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
import com.scriptboss.animeowl.core.Scanner
import com.scriptboss.animeowl.core.SearchEngine
import com.scriptboss.animeowl.core.Site
import com.scriptboss.animeowl.data.Bookmark
import com.scriptboss.animeowl.data.Store
import com.scriptboss.animeowl.net.WebChallengeSolver
import com.scriptboss.animeowl.net.WebCookieJar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

data class SiteStatus(val loading: Boolean, val count: Int = 0, val error: String? = null)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    val userAgent: String = try {
        WebSettings.getDefaultUserAgent(app)
    } catch (e: Exception) {
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
    }
    val solver = WebChallengeSolver()

    private val client = OkHttpClient.Builder()
        .cookieJar(WebCookieJar())
        .followRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val r = chain.request()
            chain.proceed(
                if (r.header("User-Agent") == null) r.newBuilder().header("User-Agent", userAgent).build() else r
            )
        }
        .build()
    private val fetcher = Fetcher(client, solver)
    private val engine = SearchEngine(fetcher)
    private val scanner = Scanner(fetcher)
    val imageLoader: ImageLoader = ImageLoader.Builder(app).okHttpClient(client).crossfade(true).build()

    // ---- appearance ----
    var amoled by mutableStateOf(store.amoled)
        private set
    var accent by mutableIntStateOf(store.accent)
        private set

    fun updateAmoled(v: Boolean) { amoled = v; store.amoled = v }
    fun updateAccent(i: Int) { accent = i; store.accent = i }

    // ---- sites ----
    var sites by mutableStateOf(store.loadSites())
        private set
    var scanning by mutableStateOf(false)
        private set
    var scanMessage by mutableStateOf<String?>(null)
        private set
    private var scanJob: Job? = null

    fun addSite(domain: String, customSearch: String) {
        if (scanning) return
        scanning = true
        scanMessage = null
        scanJob = viewModelScope.launch {
            try {
                val site = scanner.scan(domain, customSearch)
                sites = sites.filter { it.id != site.id } + site
                store.saveSites(sites)
                scanMessage = "Added ${site.name}"
            } catch (e: CancellationException) {
                throw e
            } catch (e: FetchException) {
                scanMessage = e.message ?: "Failed"
            } catch (e: Exception) {
                scanMessage = "Failed: ${e.message}"
            } finally {
                scanning = false
            }
        }
    }

    fun clearScanMessage() { scanMessage = null }

    fun removeSite(id: String) {
        sites = sites.filter { it.id != id }
        store.saveSites(sites)
    }

    fun toggleSite(id: String) {
        sites = sites.map { if (it.id == id) it.copy(enabled = !it.enabled) else it }
        store.saveSites(sites)
    }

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

    fun search() {
        val n = name.trim()
        if (n.isEmpty()) { message = "Enter an anime name"; return }
        val active = sites.filter { it.enabled }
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
                results = (results + r.hits).sortedByDescending { Matcher.rank(it, n) }
            }
            searching = false
        }
    }
}
