package com.scriptboss.animeowl.net

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/**
 * Shares cookies between the HTTP client and the in-app web view, so a bot check passed once
 * in the web view is remembered (and kept on disk) for every later search on that site.
 */
class WebCookieJar : CookieJar {
    private fun manager(): CookieManager? = try {
        CookieManager.getInstance()
    } catch (e: Exception) {
        null
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val cm = manager() ?: return
        val u = url.toString()
        cookies.forEach { cm.setCookie(u, it.toString()) }
        cm.flush()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val raw = manager()?.getCookie(url.toString()) ?: return emptyList()
        return raw.split(";").mapNotNull { Cookie.parse(url, it.trim()) }
    }
}
