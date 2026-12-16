package com.xnotes.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyUrlTest {

    @Test
    fun browseHostsAllowSpotifyAndShortLinksOnly() {
        assertTrue(SpotifyUrl.isBrowseHost("open.spotify.com"))
        assertTrue(SpotifyUrl.isBrowseHost("accounts.spotify.com"))
        assertTrue(SpotifyUrl.isBrowseHost("challenge.spotify.com"))
        assertTrue(SpotifyUrl.isBrowseHost("spotify.com"))
        assertTrue(SpotifyUrl.isBrowseHost("OPEN.SPOTIFY.COM."))
        assertTrue(SpotifyUrl.isBrowseHost("spotify.link"))

        assertFalse(SpotifyUrl.isBrowseHost("notspotify.com"))
        assertFalse(SpotifyUrl.isBrowseHost("spotify.com.evil.example"))
        assertFalse(SpotifyUrl.isBrowseHost("sub.spotify.link"))
        assertFalse(SpotifyUrl.isBrowseHost("accounts.google.com"))
        assertFalse(SpotifyUrl.isBrowseHost("play.google.com"))
        assertFalse(SpotifyUrl.isBrowseHost(""))
        assertFalse(SpotifyUrl.isBrowseHost(null))
    }

    @Test
    fun protectedMediaOriginRequiresHttpsSpotifyDomain() {
        assertTrue(SpotifyUrl.isProtectedMediaOrigin("https://open.spotify.com"))
        assertTrue(SpotifyUrl.isProtectedMediaOrigin("https://open.spotify.com/"))
        assertTrue(SpotifyUrl.isProtectedMediaOrigin("https://play.spotify.com"))
        assertTrue(SpotifyUrl.isProtectedMediaOrigin("https://spotify.com"))

        assertFalse(SpotifyUrl.isProtectedMediaOrigin("http://open.spotify.com"))
        assertFalse(SpotifyUrl.isProtectedMediaOrigin("https://spotify.link"))
        assertFalse(SpotifyUrl.isProtectedMediaOrigin("https://spotify.com.evil.example"))
        assertFalse(SpotifyUrl.isProtectedMediaOrigin("https://example.com"))
        assertFalse(SpotifyUrl.isProtectedMediaOrigin("file:///android_asset/index.html"))
        assertFalse(SpotifyUrl.isProtectedMediaOrigin(""))
        assertFalse(SpotifyUrl.isProtectedMediaOrigin(null))
    }

    @Test
    fun navigationRoutesSpotifyAndExternalLinksSafely() {
        assertEquals(
            SpotifyNavigation.Allow,
            SpotifyUrl.classifyNavigation("https://open.spotify.com/section/0JQ5DAUnp4wcj0bCb3wh3S", true),
        )
        assertEquals(
            SpotifyNavigation.Allow,
            SpotifyUrl.classifyNavigation("https://accounts.spotify.com/en/login", true),
        )
        assertEquals(
            SpotifyNavigation.Allow,
            SpotifyUrl.classifyNavigation("https://spotify.link/abc123", true),
        )
        assertEquals(
            SpotifyNavigation.UpgradeHttps("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"),
            SpotifyUrl.classifyNavigation("http://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M", true),
        )
        assertEquals(
            SpotifyNavigation.OpenExternal("https://play.google.com/store/apps/details?id=com.spotify.music"),
            SpotifyUrl.classifyNavigation("https://play.google.com/store/apps/details?id=com.spotify.music", true),
        )
        assertEquals(
            SpotifyNavigation.Allow,
            SpotifyUrl.classifyNavigation("https://www.google.com/recaptcha/api2/anchor", isForMainFrame = false),
        )
        assertEquals(SpotifyNavigation.Block, SpotifyUrl.classifyNavigation("spotify:section:0JQ5DAUnp4wcj0bCb3wh3S", true))
        assertEquals(SpotifyNavigation.Block, SpotifyUrl.classifyNavigation("intent://open.spotify.com/#Intent;end", true))
        assertEquals(SpotifyNavigation.Block, SpotifyUrl.classifyNavigation("javascript:alert(1)", true))
        assertEquals(SpotifyNavigation.Block, SpotifyUrl.classifyNavigation("file:///etc/hosts", true))
        assertEquals(SpotifyNavigation.Block, SpotifyUrl.classifyNavigation("https://", true))
    }

    @Test
    fun desktopUserAgentReusesWebViewChromeVersionAndDropsMobileMarkers() {
        val androidWv = "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/AP2A.240805.005; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/128.0.6613.88 Mobile Safari/537.36"
        val desktop = SpotifyUrl.desktopUserAgent(androidWv)
        assertEquals(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.6613.88 Safari/537.36",
            desktop,
        )
        assertFalse(desktop.contains("Mobile"))
        assertFalse(desktop.contains("; wv"))
        assertFalse(desktop.contains("Android"))

        val fallback = SpotifyUrl.desktopUserAgent(null)
        assertTrue(fallback.contains("X11; Linux x86_64"))
        assertTrue(fallback.contains("Chrome/"))
    }

    @Test
    fun cookieFlushAndDisplayLocationHandleSpotifyUrls() {
        assertTrue(SpotifyUrl.shouldFlushCookies("https://accounts.spotify.com/en/status"))
        assertTrue(SpotifyUrl.shouldFlushCookies("https://open.spotify.com/"))
        assertFalse(SpotifyUrl.shouldFlushCookies("https://spotify.link/abc"))
        assertFalse(SpotifyUrl.shouldFlushCookies("https://example.com/"))
        assertFalse(SpotifyUrl.shouldFlushCookies(null))

        assertEquals(
            "open.spotify.com/section/0JQ5DAUnp4wcj0bCb3wh3S",
            SpotifyUrl.displayLocation(SpotifyUrl.HOME_URL),
        )
        assertEquals(
            "open.spotify.com",
            SpotifyUrl.displayLocation("https://open.spotify.com/"),
        )
        assertEquals(
            "spotify.com/us/legal",
            SpotifyUrl.displayLocation("https://www.spotify.com/us/legal/"),
        )
    }
}
