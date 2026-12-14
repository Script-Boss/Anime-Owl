package com.scriptboss.animeowl.data

import com.scriptboss.animeowl.core.Site

object Defaults {
    val sites: List<Site> = listOf(
        Site("aniyan.to", "aniyan.to", "https://aniyan.to", "https://aniyan.to/search?keyword={q+}", load = "browser"),
        Site("gotaku.to", "gotaku.to", "https://gotaku.to", "https://gotaku.to/search?keyword={q+}", load = "browser"),
        Site("animex.one", "animex.one", "https://animex.one", "https://animex.one/catalog?search={q+}", load = "browser"),
    )
}
