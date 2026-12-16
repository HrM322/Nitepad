package com.xnotes.ui

import java.net.URI
import java.util.Locale

/** Routing outcome for a URL encountered inside the embedded Spotify WebView. */
internal sealed class SpotifyNavigation {
    data object Allow : SpotifyNavigation()
    data class UpgradeHttps(val url: String) : SpotifyNavigation()
    data class OpenExternal(val url: String) : SpotifyNavigation()
    data object Block : SpotifyNavigation()
}

/**
 * Pure-Kotlin URL routing, protected-media origin checks, and desktop user-agent helpers for the
 * embedded Spotify Web Player. Kept free of `android.*` types for direct JVM unit testing.
 */
internal object SpotifyUrl {
    const val HOME_URL = "https://open.spotify.com/section/0JQ5DAUnp4wcj0bCb3wh3S"
    const val WEB_PLAYER_ROOT_URL = "https://open.spotify.com/"
    private const val FALLBACK_CHROME_VERSION = "131.0.0.0"
    private val CHROME_VERSION = Regex("Chrome/(\\d+(?:\\.\\d+)*)")

    fun normalizeHost(host: String?): String =
        host?.trim()?.lowercase(Locale.ROOT)?.trimEnd('.').orEmpty()

    /** True for first-party `spotify.com` domains (`open.spotify.com`, `accounts.spotify.com`, …). */
    fun isSpotifyHost(host: String?): Boolean {
        val h = normalizeHost(host)
        return h == "spotify.com" || h.endsWith(".spotify.com")
    }

    /** Hosts permitted to render as top-level pages inside the embedded Spotify WebView. */
    fun isBrowseHost(host: String?): Boolean {
        val h = normalizeHost(host)
        return isSpotifyHost(h) || h == "spotify.link"
    }

    /**
     * Only HTTPS `spotify.com` origins may receive WebView's `RESOURCE_PROTECTED_MEDIA_ID` grant
     * required for Widevine EME playback in the Spotify Web Player.
     */
    fun isProtectedMediaOrigin(origin: String?): Boolean {
        if (origin.isNullOrBlank()) return false
        val uri = runCatching { URI(origin) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && isSpotifyHost(uri.host)
    }

    /** Flush WebView cookies to disk promptly after loading first-party Spotify pages (e.g. login). */
    fun shouldFlushCookies(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching { URI(url).host }.getOrNull()
        return isSpotifyHost(host)
    }

    /**
     * Builds a desktop Linux Chrome User-Agent reusing the device WebView's own Chromium version
     * (and dropping `; wv`, `Version/4.0`, and `Mobile`) so `open.spotify.com` serves the full
     * Web Player instead of prompting to leave for the mobile app.
     */
    fun desktopUserAgent(defaultUserAgent: String?): String {
        val version = defaultUserAgent
            ?.let { CHROME_VERSION.find(it)?.groupValues?.getOrNull(1) }
            ?.takeIf { it.isNotBlank() }
            ?: FALLBACK_CHROME_VERSION
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Safari/537.36"
    }

    fun classifyNavigation(url: String, isForMainFrame: Boolean): SpotifyNavigation {
        val uri = runCatching { URI(url) }.getOrNull() ?: return SpotifyNavigation.Block
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return SpotifyNavigation.Block
        // Block non-HTTP(S) schemes (including `spotify:` and `intent:`) so page scripts cannot
        // silently bounce the user out of Nitepad; the menu still offers an explicit external open.
        if (scheme != "https" && scheme != "http") return SpotifyNavigation.Block
        val host = normalizeHost(uri.host)
        if (host.isEmpty()) return SpotifyNavigation.Block
        if (isBrowseHost(host)) {
            return if (scheme == "http") {
                SpotifyNavigation.UpgradeHttps("https://" + url.substring(7))
            } else {
                SpotifyNavigation.Allow
            }
        }
        return if (isForMainFrame) SpotifyNavigation.OpenExternal(url) else SpotifyNavigation.Allow
    }

    fun displayLocation(url: String): String {
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        val host = normalizeHost(uri.host).removePrefix("www.")
        if (host.isEmpty()) return url
        val path = uri.path?.trimEnd('/').orEmpty()
        return if (path.isEmpty()) host else "$host$path"
    }
}
