<p align="center"><img src="art/icon-512.png" width="120" alt="Anime Owl"></p>

<h1 align="center">Anime Owl</h1>

<p align="center">One search box for all your anime sites.<br>Native Android app written in Kotlin.</p>

## What it does

- **Add sites by domain.** Open Sites, tap +, enter the address and tap Scan. The app finds the site's search on its own. If it can't, enter the search URL with `{q}`, `{q+}` or `{q-}` where the title goes.
- **Search every site at once.** Results from all sites arrive together; filter by site with the chips on top.
- **Three search boxes.**

  | Name | Season | Episode | Result |
  |------|--------|---------|--------|
  | filled | – | – | every season, every episode |
  | filled | filled | – | that season, every episode |
  | filled | filled | filled | that episode |

  Season and episode can also be used on their own with a name (e.g. name + episode).
- **Sites that draw results with scripts.** The in-app browser loads the page like a normal browser, waits for the results and reads them. Each site can be set to Auto, Direct or In-app browser.
- **Sites with bot checks.** When a site shows a browser check, a window opens, passes it, and the cookies are saved for later searches.
- **Bookmarks** live in the left panel.
- **Appearance.** AMOLED black and accent colors in Settings.

## Build

Requires JDK 17 and the Android SDK.

```
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`. It is built for `arm64-v8a` and signed with the debug key, so it installs directly. A GitHub Actions workflow in `.github/workflows/build.yml` produces the same APK on every push.

## Layout

```
app/src/main/kotlin/com/scriptboss/animeowl/
  core/   search engine, site scanner, name/season/episode matching (no Android code)
  net/    shared cookie jar and the browser-check window
  data/   saved sites and bookmarks
  ui/     screens and theme
```
