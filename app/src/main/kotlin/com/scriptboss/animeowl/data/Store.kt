package com.scriptboss.animeowl.data

import android.content.Context
import com.scriptboss.animeowl.core.Site
import org.json.JSONArray
import org.json.JSONObject

data class Bookmark(
    val title: String,
    val url: String,
    val thumb: String?,
    val siteName: String,
)

class Store(context: Context) {
    private val sp = context.getSharedPreferences("anime_owl", Context.MODE_PRIVATE)

    var amoled: Boolean
        get() = sp.getBoolean("amoled", false)
        set(v) = sp.edit().putBoolean("amoled", v).apply()

    var accent: Int
        get() = sp.getInt("accent", 0)
        set(v) = sp.edit().putInt("accent", v).apply()

    fun loadSites(): List<Site> = readArray("sites") { o ->
        Site(
            id = o.getString("id"),
            name = o.getString("name"),
            baseUrl = o.getString("baseUrl"),
            searchUrl = o.getString("searchUrl"),
            enabled = o.optBoolean("enabled", true),
        )
    }

    fun saveSites(list: List<Site>) = writeArray("sites", list) { s ->
        JSONObject()
            .put("id", s.id).put("name", s.name).put("baseUrl", s.baseUrl)
            .put("searchUrl", s.searchUrl).put("enabled", s.enabled)
    }

    fun loadBookmarks(): List<Bookmark> = readArray("bookmarks") { o ->
        Bookmark(
            title = o.getString("title"),
            url = o.getString("url"),
            thumb = o.optString("thumb").ifBlank { null },
            siteName = o.optString("siteName"),
        )
    }

    fun saveBookmarks(list: List<Bookmark>) = writeArray("bookmarks", list) { b ->
        JSONObject()
            .put("title", b.title).put("url", b.url)
            .put("thumb", b.thumb ?: "").put("siteName", b.siteName)
    }

    private fun <T> readArray(key: String, parse: (JSONObject) -> T): List<T> {
        val raw = sp.getString(key, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { parse(arr.getJSONObject(it)) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun <T> writeArray(key: String, list: List<T>, toJson: (T) -> JSONObject) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        sp.edit().putString(key, arr.toString()).apply()
    }
}
