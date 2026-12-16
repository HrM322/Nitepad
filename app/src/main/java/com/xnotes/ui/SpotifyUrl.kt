package com.xnotes.ui

import java.net.URI
import java.util.Locale

/** Routing outcome for a URL encountered inside the embedded Spotify WebView or its auth popup. */
internal sealed class SpotifyNavigation {
    data object Allow : SpotifyNavigation()
    data class UpgradeHttps(val url: String) : SpotifyNavigation()
    data class OpenExternal(val url: String) : SpotifyNavigation()
    data object Block : SpotifyNavigation()
}

/**
 * Computed `<meta name="viewport">` parameters used to fit Spotify's desktop Web Player cleanly
 * inside a narrow split pane without clipping playback controls off-screen.
 */
internal data class SpotifyViewportSpec(
    val widthPx: Int,
    val initialScale: Float,
    val minScale: Float,
) {
    val metaContent: String
        get() = String.format(
            Locale.US,
            "width=%d, initial-scale=%.4f, minimum-scale=%.4f, maximum-scale=2.5, user-scalable=yes",
            widthPx,
            initialScale,
            minScale,
        )
}

/**
 * Pure-Kotlin URL routing, protected-media origin checks, cookie inspection, notification copy, and
 * user-agent helpers for the embedded Spotify Web Player. Kept free of `android.*` types for direct
 * JVM unit testing.
 */
internal object SpotifyUrl {
    const val HOME_URL = "https://open.spotify.com/section/0JQ5DAUnp4wcj0bCb3wh3S"
    const val WEB_PLAYER_ROOT_URL = "https://open.spotify.com/"
    const val LOGIN_URL =
        "https://accounts.spotify.com/en/login?continue=https%3A%2F%2Fopen.spotify.com%2Fsection%2F0JQ5DAUnp4wcj0bCb3wh3S"
    const val ACCOUNT_URL = "https://www.spotify.com/account/overview/"

    val COOKIE_ORIGINS = listOf(
        "https://open.spotify.com",
        "https://accounts.spotify.com",
        "https://spotify.com",
    )

    private const val FALLBACK_CHROME_VERSION = "131.0.0.0"
    private val CHROME_VERSION = Regex("Chrome/(\\d+(?:\\.\\d+)*)")
    private val WEBVIEW_TOKEN = Regex(";\\s*wv\\b")
    private val VERSION_TOKEN = Regex("\\bVersion/\\d+(?:\\.\\d+)*\\s*")
    private val MULTI_SPACE = Regex("\\s+")

    /** Federated identity providers offered on `accounts.spotify.com`. */
    private val AUTH_HOSTS = setOf(
        "appleid.apple.com",
        "facebook.com",
        "www.facebook.com",
        "m.facebook.com",
        "accounts.google.com",
        "accounts.youtube.com",
        "myaccount.google.com",
    )

    private val GENERIC_TITLES = setOf(
        "spotify",
        "spotify – web player",
        "spotify - web player",
        "spotify – web player: music for everyone",
        "spotify - web player: music for everyone",
        "login - spotify",
        "log in - spotify",
        "login – spotify",
        "log in – spotify",
    )

    fun normalizeHost(host: String?): String =
        host?.trim()?.lowercase(Locale.ROOT)?.trimEnd('.').orEmpty()

    /** True for first-party `spotify.com` domains (`open.spotify.com`, `accounts.spotify.com`, …). */
    fun isSpotifyHost(host: String?): Boolean {
        val h = normalizeHost(host)
        return h == "spotify.com" || h.endsWith(".spotify.com")
    }

    /** True for Spotify hosts and short share links (`spotify.link`). */
    fun isBrowseHost(host: String?): Boolean {
        val h = normalizeHost(host)
        return isSpotifyHost(h) || h == "spotify.link"
    }

    /** True for federated sign-in providers used by `accounts.spotify.com`. */
    fun isAuthHost(host: String?): Boolean = normalizeHost(host) in AUTH_HOSTS

    /** Hosts permitted to render as top-level pages inside the Spotify WebView or its auth popup. */
    fun isInAppHost(host: String?): Boolean = isBrowseHost(host) || isAuthHost(host)

    /** True while the WebView is currently showing Spotify's login flow or a federated sign-in provider. */
    fun isAuthPage(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = normalizeHost(runCatching { URI(url).host }.getOrNull())
        return host == "accounts.spotify.com" || isAuthHost(host)
    }

    /**
     * Only HTTPS `spotify.com` origins may receive WebView's `RESOURCE_PROTECTED_MEDIA_ID` grant
     * required for Widevine EME playback. Never granted to `spotify.link` or third-party OAuth hosts.
     */
    fun isProtectedMediaOrigin(origin: String?): Boolean {
        if (origin.isNullOrBlank()) return false
        val uri = runCatching { URI(origin) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && isSpotifyHost(uri.host)
    }

    /** Flush WebView cookies to disk promptly after loading Spotify or sign-in provider pages. */
    fun shouldFlushCookies(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching { URI(url).host }.getOrNull()
        return isSpotifyHost(host) || isAuthHost(host)
    }

    /**
     * Checks all supplied `Cookie` header jars for a non-empty `sp_dc` Spotify session cookie.
     * Callers should pass both `open.spotify.com` and `accounts.spotify.com` jars because either
     * jar may be populated first.
     */
    fun hasSessionCookie(vararg cookieHeaders: String?): Boolean {
        for (header in cookieHeaders) {
            if (header.isNullOrBlank()) continue
            for (part in header.split(';')) {
                val eq = part.indexOf('=')
                if (eq <= 0) continue
                val name = part.substring(0, eq).trim()
                val value = part.substring(eq + 1).trim()
                if (name == "sp_dc" && value.isNotEmpty()) return true
            }
        }
        return false
    }

    /** Extracts distinct non-empty cookie names from a `CookieManager.getCookie` header string. */
    fun extractCookieNames(cookieHeader: String?): List<String> {
        if (cookieHeader.isNullOrBlank()) return emptyList()
        val out = LinkedHashSet<String>()
        for (part in cookieHeader.split(';')) {
            val eq = part.indexOf('=')
            val name = (if (eq >= 0) part.substring(0, eq) else part).trim()
            if (name.isNotEmpty()) out += name
        }
        return out.toList()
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

    /**
     * Strips only the embedded-WebView markers (`; wv` and `Version/4.0`) from the device's default
     * mobile User-Agent so login/anti-bot checks see a standard Chrome mobile UA matching the engine.
     */
    fun mobileUserAgent(defaultUserAgent: String?): String? {
        if (defaultUserAgent.isNullOrBlank()) return null
        return defaultUserAgent
            .replace(WEBVIEW_TOKEN, "")
            .replace(VERSION_TOKEN, "")
            .replace(MULTI_SPACE, " ")
            .trim()
            .ifEmpty { null }
    }

    fun classifyNavigation(url: String, isForMainFrame: Boolean): SpotifyNavigation {
        val uri = runCatching { URI(url) }.getOrNull() ?: return SpotifyNavigation.Block
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return SpotifyNavigation.Block
        // Block non-HTTP(S) schemes (including `spotify:` and `intent:`) so page scripts cannot
        // silently bounce the user out of Nitepad; the menu still offers an explicit external open.
        if (scheme != "https" && scheme != "http") return SpotifyNavigation.Block
        val host = normalizeHost(uri.host)
        if (host.isEmpty()) return SpotifyNavigation.Block
        if (isInAppHost(host)) {
            return if (scheme == "http") {
                SpotifyNavigation.UpgradeHttps("https://" + url.substring(7))
            } else {
                SpotifyNavigation.Allow
            }
        }
        return if (isForMainFrame) SpotifyNavigation.OpenExternal(url) else SpotifyNavigation.Allow
    }

    fun classifyPopupNavigation(url: String): SpotifyNavigation =
        classifyNavigation(url, isForMainFrame = true)

    fun displayLocation(url: String): String {
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        val host = normalizeHost(uri.host).removePrefix("www.")
        if (host.isEmpty()) return url
        val path = uri.path?.trimEnd('/').orEmpty()
        return if (path.isEmpty()) host else "$host$path"
    }

    /** True when Spotify's page `<title>` reflects an active track/episode rather than a generic shell or login page. */
    fun hasTrackTitle(rawTitle: String?): Boolean {
        val trimmed = rawTitle?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower in GENERIC_TITLES) return false
        if (lower.startsWith("spotify – ") || lower.startsWith("spotify - ")) return false
        if (lower.endsWith(" – spotify") || lower.endsWith(" - spotify")) return false
        if (lower.startsWith("http://") || lower.startsWith("https://")) return false
        return true
    }

    /** Virtual desktop width (CSS px) used when scaling `open.spotify.com` into a narrow split pane. */
    const val DESKTOP_FIT_WIDTH_DP = 860
    /** Lower bound on automatic split-pane zoom-out so controls stay legible; users can pan horizontally below this. */
    const val DESKTOP_FIT_MIN_SCALE = 0.38f

    /** True only for HTTPS `open.spotify.com` (never auth, account, short-link, or third-party hosts). */
    fun isWebPlayerUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && normalizeHost(uri.host) == "open.spotify.com"
    }

    /**
     * Returns a scaled desktop viewport spec when `open.spotify.com` is shown in desktop mode inside
     * a pane narrower than [DESKTOP_FIT_WIDTH_DP]. Returns null for auth/OAuth pages, mobile mode,
     * and wide panes so the page renders at its native 1:1 viewport.
     */
    fun splitViewportSpec(url: String?, desktopMode: Boolean, paneWidthDp: Int): SpotifyViewportSpec? {
        if (!desktopMode || paneWidthDp <= 0 || paneWidthDp >= DESKTOP_FIT_WIDTH_DP) return null
        if (!isWebPlayerUrl(url)) return null
        val scale = (paneWidthDp.toFloat() / DESKTOP_FIT_WIDTH_DP.toFloat()).coerceIn(DESKTOP_FIT_MIN_SCALE, 1f)
        return SpotifyViewportSpec(
            widthPx = DESKTOP_FIT_WIDTH_DP,
            initialScale = scale,
            minScale = minOf(scale, DESKTOP_FIT_MIN_SCALE),
        )
    }

    /** Formats Spotify's page `<title>` (typically `"Track • Artist"` while playing) for the media notification. */
    fun notificationText(
        rawTitle: String?,
        defaultTitle: String,
        defaultSubtitle: String,
        playingSubtitle: String,
    ): Pair<String, String> {
        if (!hasTrackTitle(rawTitle)) {
            return defaultTitle to defaultSubtitle
        }
        return rawTitle!!.trim() to playingSubtitle
    }
}
