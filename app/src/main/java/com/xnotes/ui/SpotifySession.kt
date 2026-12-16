package com.xnotes.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Message
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.xnotes.R
import com.xnotes.platform.SpotifyPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val SPOTIFY_HOME_URL = "https://open.spotify.com/section/0JQ5DAUnp4wcj0bCb3wh3S"
internal const val SPOTIFY_SURFACE_ARGB = 0xFF121212.toInt()

internal fun spotifyAccent(isDark: Boolean): Color =
    if (isDark) Color(0xFF1ED760) else Color(0xFF169C46)

/**
 * [WebView] subclass that keeps reporting [View.VISIBLE] to Chromium's window-visibility hook while
 * [keepAliveInBackground] is enabled, preventing Chromium from freezing JS timers and pausing audio
 * when the user switches apps or turns off the screen.
 */
private class SpotifyWebView(context: Context) : WebView(context) {
    var keepAliveInBackground: Boolean = true

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (keepAliveInBackground && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }
}

/**
 * Holds a single live [WebView] for the Spotify Web Player (`open.spotify.com`) plus an optional
 * in-app sign-in popup [WebView] for `window.open` / federated OAuth flows.
 *
 * Lazily created on first open (no network traffic or memory overhead beforehand). Once [started],
 * [SpotifyKeepAliveHost] keeps the [WebView] attached offscreen whenever the visible pane is hidden
 * or replaced by ExamSIDE, and [SpotifyPlaybackService] runs as a `mediaPlayback` foreground
 * service (when [backgroundPlayback] is on and a track is playing or Nitepad moves to the
 * background) so music keeps playing while switching apps or locking the screen.
 */
@Stable
class SpotifySession(context: Context) {
    private val appContext = context.applicationContext

    var currentUrl by mutableStateOf(SPOTIFY_HOME_URL)
        private set
    var title by mutableStateOf("")
        private set
    var progress by mutableIntStateOf(0)
        private set
    var loading by mutableStateOf(false)
        private set
    var canGoBack by mutableStateOf(false)
        private set
    var canGoForward by mutableStateOf(false)
        private set
    var errorText by mutableStateOf<String?>(null)
        private set
    var desktopMode by mutableStateOf(true)
        private set
    var backgroundPlayback by mutableStateOf(true)
        private set
    var signedIn by mutableStateOf(false)
        private set
    var started by mutableStateOf(false)
        private set
    var popupWebView by mutableStateOf<WebView?>(null)
        private set
    var popupUrl by mutableStateOf("")
        private set
    var popupTitle by mutableStateOf("")
        private set
    internal var viewGeneration by mutableIntStateOf(0)
        private set
    internal var webViewAlive by mutableStateOf(false)
        private set

    val isOnAuthPage: Boolean
        get() = SpotifyUrl.isAuthPage(currentUrl)

    val canHandleBack: Boolean
        get() = popupWebView != null || canGoBack

    internal var onOpenExternal: ((String) -> Unit)? = null
    internal var onExternalStop: (() -> Unit)? = null
    internal var notificationPrompted: Boolean = false
    internal var lastWidthPx: Int = 0
        private set
    internal var lastHeightPx: Int = 0
        private set

    private var webView: SpotifyWebView? = null
    private var defaultUserAgent: String? = null
    private var hostToken = 0
    private var wasInteractive = false
    private var inBackground = false
    private var stoppedWithoutBg = false
    private var serviceStarted = false
    private var lastNotifiedTitle: String? = null
    private var lastAuthCheckMs: Long = 0L
    private var lastPaneWidthDp: Int = 0
    private var lastAppliedViewportKey: String? = null
    private val cookieScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Returns the shared [WebView] (or a harmless placeholder [View] if Android System WebView is
     * unavailable/disabled), paired with a monotonic token so an outgoing slot's delayed [release]
     * cannot detach it after a newer slot has claimed it. Pass [interactive] = false when parking
     * offscreen for playback while hidden.
     */
    internal fun acquire(context: Context, interactive: Boolean): Pair<Int, View> {
        val wv = webView ?: runCatching { buildWebView(context) }.onFailure {
            loading = false
            progress = 0
            webViewAlive = false
            errorText = appContext.getString(R.string.webview_unavailable)
        }.getOrNull()?.also {
            webView = it
            webViewAlive = true
        } ?: return 0 to View(context)

        if (wasInteractive && wv.width > 0 && wv.height > 0) {
            lastWidthPx = wv.width
            lastHeightPx = wv.height
        }
        wasInteractive = interactive
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        wv.visibility = View.VISIBLE
        wv.alpha = 1f
        wv.translationX = 0f
        wv.translationY = 0f
        wv.scaleX = 1f
        wv.scaleY = 1f
        wv.isFocusable = interactive
        wv.isFocusableInTouchMode = interactive
        wv.importantForAccessibility = if (interactive) {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        if (!interactive) wv.clearFocus()
        started = true
        if (!stoppedWithoutBg) {
            wv.onResume()
            wv.resumeTimers()
        }
        if (interactive) {
            wv.post {
                wv.requestLayout()
                wv.invalidate()
            }
            if (lastPaneWidthDp > 0 && !loading) {
                applySplitViewport(wv, currentUrl, force = false)
            }
        }
        val token = ++hostToken
        return token to wv
    }

    internal fun release(token: Int) {
        if (token != 0 && hostToken == token) {
            val wv = webView ?: return
            if (wasInteractive && wv.width > 0 && wv.height > 0) {
                lastWidthPx = wv.width
                lastHeightPx = wv.height
            }
            (wv.parent as? ViewGroup)?.removeView(wv)
        }
    }

    fun onActivityResume() {
        inBackground = false
        stoppedWithoutBg = false
        SpotifyPlaybackService.setInBackground(false)
        webView?.onResume()
    }

    fun onActivityPause() {
        inBackground = true
        if (!started) return
        flushCookies()
        if (backgroundPlayback) {
            // Start the foreground service right before backgrounding if the player is open (not on
            // a login screen) so Android 14+ preserves network/audio across app switch & screen off.
            if (!serviceStarted && !isOnAuthPage && isOnSpotifyHost()) {
                ensureServiceStarted()
            }
            if (serviceStarted) {
                SpotifyPlaybackService.setInBackground(true)
            }
        }
    }

    fun onActivityStop() {
        if (!started) return
        flushCookies()
        if (!backgroundPlayback) {
            stoppedWithoutBg = true
            webView?.onPause()
        }
    }

    fun goBack() {
        val popup = popupWebView
        if (popup != null) {
            if (popup.canGoBack()) popup.goBack() else closePopup()
            return
        }
        val wv = webView ?: return
        if (wv.canGoBack()) {
            errorText = null
            wv.goBack()
        }
    }

    fun goForward() {
        val wv = webView ?: return
        if (wv.canGoForward()) {
            errorText = null
            wv.goForward()
        }
    }

    fun reloadOrStop() {
        val wv = webView
        if (wv == null) {
            errorText = null
            viewGeneration++
            return
        }
        if (loading) {
            wv.stopLoading()
            loading = false
        } else {
            errorText = null
            if (wv.url.isNullOrBlank()) wv.loadUrl(currentUrl) else wv.reload()
        }
    }

    fun goHome() {
        closePopup()
        load(SPOTIFY_HOME_URL)
    }

    fun openWebPlayerRoot() {
        closePopup()
        load(SpotifyUrl.WEB_PLAYER_ROOT_URL)
    }

    fun openLogin() {
        closePopup()
        load(SpotifyUrl.LOGIN_URL)
    }

    fun openAccount() {
        closePopup()
        load(SpotifyUrl.ACCOUNT_URL)
    }

    /** Clears only Spotify's cookies and origin storage (leaving ExamSIDE sessions untouched). */
    fun signOut() {
        closePopup()
        stopService()
        runCatching {
            val cm = CookieManager.getInstance()
            for (origin in SpotifyUrl.COOKIE_ORIGINS) {
                for (name in SpotifyUrl.extractCookieNames(cm.getCookie(origin))) {
                    cm.setCookie(origin, "$name=; Max-Age=0; Path=/; Secure")
                    cm.setCookie(origin, "$name=; Max-Age=0; Domain=.spotify.com; Path=/; Secure")
                    cm.setCookie(origin, "$name=; Max-Age=0; Path=/")
                }
            }
            cm.flush()
            val storage = WebStorage.getInstance()
            storage.deleteOrigin("https://open.spotify.com")
            storage.deleteOrigin("https://accounts.spotify.com")
        }
        signedIn = false
        title = ""
        load(SPOTIFY_HOME_URL)
    }

    fun toggleDesktopMode() {
        desktopMode = !desktopMode
        lastAppliedViewportKey = null
        val wv = webView ?: return
        wv.settings.userAgentString = resolvedUserAgent()
        errorText = null
        wv.reload()
    }

    /**
     * Records the visible WebView pane width (dp) so `open.spotify.com` in desktop mode scales to
     * fit narrow split-screen panes instead of clipping playback controls off-screen.
     */
    internal fun updateViewportWidth(widthDp: Int) {
        val clamped = widthDp.coerceAtLeast(0)
        if (clamped == lastPaneWidthDp) return
        lastPaneWidthDp = clamped
        applySplitViewport(webView, currentUrl, force = false)
    }

    private fun applySplitViewport(view: WebView?, url: String?, force: Boolean) {
        val wv = view ?: return
        // Never touch viewport or CSS on login, OAuth, or third-party pages.
        if (!SpotifyUrl.isWebPlayerUrl(url)) {
            lastAppliedViewportKey = null
            return
        }
        val spec = SpotifyUrl.splitViewportSpec(url, desktopMode, lastPaneWidthDp)
        val key = spec?.metaContent ?: "default"
        if (!force && key == lastAppliedViewportKey) return
        lastAppliedViewportKey = key
        val content = spec?.metaContent ?: "width=device-width, initial-scale=1, maximum-scale=2.5, user-scalable=yes"
        val enableCss = spec != null
        val js = """
            (function(){
              var head = document.head || document.documentElement;
              if (!head) return;
              var meta = document.querySelector('meta[name="viewport"]');
              if (!meta) {
                meta = document.createElement('meta');
                meta.name = 'viewport';
                head.appendChild(meta);
              }
              if (meta.content !== '$content') meta.content = '$content';
              var id = 'nitepad-split-fit';
              var st = document.getElementById(id);
              if ($enableCss) {
                if (!st) {
                  st = document.createElement('style');
                  st.id = id;
                  st.textContent = 'html,body{overflow-x:auto !important;min-height:100% !important;}';
                  head.appendChild(st);
                }
              } else if (st && st.parentNode) {
                st.parentNode.removeChild(st);
              }
            })();
        """.trimIndent()
        wv.evaluateJavascript(js, null)
    }

    fun toggleBackgroundPlayback() {
        backgroundPlayback = !backgroundPlayback
        webView?.let { wv ->
            wv.keepAliveInBackground = backgroundPlayback
            runCatching { wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, !backgroundPlayback) }
        }
        if (started) {
            if (backgroundPlayback) {
                if (SpotifyUrl.hasTrackTitle(title) || inBackground) {
                    ensureServiceStarted()
                    SpotifyPlaybackService.setInBackground(inBackground)
                }
            } else {
                stopService()
            }
        }
    }

    fun togglePlayPause() {
        val wv = webView ?: return
        if (!isOnSpotifyHost()) return
        if (backgroundPlayback && serviceStarted && inBackground) {
            SpotifyPlaybackService.setInBackground(true)
        }
        val js = """
            (function(){
              var btn = document.querySelector('button[data-testid="control-button-playpause"]');
              if (btn) { btn.click(); return; }
              var m = document.querySelector('audio, video');
              if (m) { if (m.paused) m.play(); else m.pause(); }
            })();
        """.trimIndent()
        wv.evaluateJavascript(js, null)
    }

    fun skipNext() {
        val wv = webView ?: return
        if (!isOnSpotifyHost()) return
        if (backgroundPlayback && serviceStarted && inBackground) {
            SpotifyPlaybackService.setInBackground(true)
        }
        wv.evaluateJavascript(
            "(function(){var b=document.querySelector('button[data-testid=\"control-button-skip-forward\"]');if(b)b.click();})();",
            null,
        )
    }

    fun closePopup() {
        val popup = popupWebView ?: return
        popupWebView = null
        popupUrl = ""
        popupTitle = ""
        runCatching { popup.stopLoading() }
        (popup.parent as? ViewGroup)?.removeView(popup)
        runCatching { popup.destroy() }
        flushCookies()
        refreshAuthState(force = true)
    }

    /** Stops playback, tears down the live [WebView] and service, keeping [currentUrl] for next open. */
    fun stopAndReset() {
        closePopup()
        stopService()
        webView?.let { wv ->
            wv.keepAliveInBackground = false
            flushCookies()
            runCatching { wv.stopLoading() }
            (wv.parent as? ViewGroup)?.removeView(wv)
            runCatching { wv.destroy() }
        }
        webView = null
        lastAppliedViewportKey = null
        webViewAlive = false
        started = false
        loading = false
        progress = 0
        canGoBack = false
        canGoForward = false
        errorText = null
        wasInteractive = false
        stoppedWithoutBg = false
        hostToken++
    }

    fun destroy() {
        stopAndReset()
        cookieScope.cancel()
        onOpenExternal = null
        onExternalStop = null
    }

    private fun load(url: String) {
        errorText = null
        currentUrl = url
        val wv = webView
        if (wv == null) viewGeneration++ else wv.loadUrl(url)
    }

    private fun isOnSpotifyHost(): Boolean =
        SpotifyUrl.isSpotifyHost(runCatching { Uri.parse(currentUrl).host }.getOrNull())

    private fun resolvedUserAgent(): String? =
        if (desktopMode) {
            SpotifyUrl.desktopUserAgent(defaultUserAgent)
        } else {
            SpotifyUrl.mobileUserAgent(defaultUserAgent) ?: defaultUserAgent
        }

    private fun flushCookies() {
        cookieScope.launch {
            runCatching { CookieManager.getInstance().flush() }
        }
    }

    private fun refreshAuthState(force: Boolean = false) {
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastAuthCheckMs < 2_000L) return
        lastAuthCheckMs = now
        cookieScope.launch {
            val authed = runCatching {
                val cm = CookieManager.getInstance()
                SpotifyUrl.hasSessionCookie(
                    cm.getCookie("https://open.spotify.com"),
                    cm.getCookie("https://accounts.spotify.com"),
                    cm.getCookie("https://spotify.com"),
                )
            }.getOrNull() ?: return@launch
            withContext(Dispatchers.Main.immediate) {
                if (authed != signedIn) signedIn = authed
            }
        }
    }

    private fun ensureServiceStarted() {
        SpotifyPlaybackService.bridge = SpotifyPlaybackService.Bridge(
            onPlayPause = ::togglePlayPause,
            onNext = ::skipNext,
            onStop = {
                val external = onExternalStop
                if (external != null) external() else stopAndReset()
            },
        )
        SpotifyPlaybackService.start(appContext, title)
        lastNotifiedTitle = title
        serviceStarted = true
    }

    private fun stopService() {
        serviceStarted = false
        lastNotifiedTitle = null
        SpotifyPlaybackService.bridge = null
        SpotifyPlaybackService.stop(appContext)
    }

    private fun syncNotificationTitle() {
        if (!started || !backgroundPlayback) return
        if (!serviceStarted) {
            // Avoid showing an ongoing "Playing in background" notification before the user starts
            // a track; start it as soon as Spotify reports an actual track/episode title.
            if (SpotifyUrl.hasTrackTitle(title) && !isOnAuthPage) {
                ensureServiceStarted()
            }
            return
        }
        if (title != lastNotifiedTitle) {
            lastNotifiedTitle = title
            SpotifyPlaybackService.update(appContext, title)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildWebView(context: Context): SpotifyWebView {
        val wv = SpotifyWebView(context)
        wv.keepAliveInBackground = backgroundPlayback
        wv.setInitialScale(0)
        wv.overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        runCatching { wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, !backgroundPlayback) }
        defaultUserAgent = wv.settings.userAgentString
        with(wv.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = resolvedUserAgent()
        }
        // Spotify Web Player is natively dark; keep algorithmic darkening off so album art and
        // dark surfaces are never inverted.
        wv.setBackgroundColor(SPOTIFY_SURFACE_ARGB)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wv.settings.isAlgorithmicDarkeningAllowed = false
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            wv.settings.forceDark = WebSettings.FORCE_DARK_OFF
        }
        // Enable third-party cookies solely on the Spotify WebView so `accounts.spotify.com`
        // anti-bot challenges (reCAPTCHA / Turnstile) and Storage Access API calls can complete.
        runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(wv, true)
        }
        refreshAuthState()

        wv.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                return when (val decision = SpotifyUrl.classifyNavigation(url, request.isForMainFrame)) {
                    SpotifyNavigation.Allow -> false
                    SpotifyNavigation.Block -> true
                    is SpotifyNavigation.UpgradeHttps -> {
                        view?.loadUrl(decision.url)
                        true
                    }
                    is SpotifyNavigation.OpenExternal -> {
                        onOpenExternal?.invoke(decision.url)
                        true
                    }
                }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                loading = true
                progress = 10
                errorText = null
                if (!url.isNullOrBlank()) currentUrl = url
                syncNav(view)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                loading = false
                progress = 100
                if (!url.isNullOrBlank()) {
                    currentUrl = url
                    if (SpotifyUrl.shouldFlushCookies(url)) flushCookies()
                }
                view?.title?.takeIf { it.isNotBlank() && it != url }?.let { title = it }
                refreshAuthState(force = true)
                syncNotificationTitle()
                syncNav(view)
                applySplitViewport(view, url ?: currentUrl, force = true)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                if (!url.isNullOrBlank()) currentUrl = url
                view?.title?.takeIf { it.isNotBlank() && it != url }?.let { title = it }
                refreshAuthState()
                syncNotificationTitle()
                syncNav(view)
                applySplitViewport(view, url ?: currentUrl, force = false)
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    loading = false
                    progress = 0
                    errorText = error?.description?.toString()?.takeIf { it.isNotBlank() } ?: ""
                }
            }

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                if (view === webView) {
                    stopService()
                    webView = null
                    webViewAlive = false
                    lastAppliedViewportKey = null
                    loading = false
                    progress = 0
                    canGoBack = false
                    canGoForward = false
                    errorText = appContext.getString(R.string.webview_crashed)
                    (view?.parent as? ViewGroup)?.removeView(view)
                    runCatching { view?.destroy() }
                    hostToken++
                    viewGeneration++
                }
                return true
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (newProgress != progress && (loading || newProgress >= 100)) progress = newProgress
                if (newProgress >= 100 && loading) loading = false
            }

            override fun onReceivedTitle(view: WebView?, newTitle: String?) {
                if (!newTitle.isNullOrBlank()) {
                    title = newTitle
                    syncNotificationTitle()
                }
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                if (request == null) return
                val origin = request.origin?.toString()
                val resources = request.resources ?: emptyArray()
                // Grant strictly PROTECTED_MEDIA_ID (Widevine EME) to HTTPS Spotify origins; deny
                // camera, microphone, MIDI, or any other protected resource.
                if (SpotifyUrl.isProtectedMediaOrigin(origin) &&
                    PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID in resources
                ) {
                    request.grant(arrayOf(PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID))
                } else {
                    request.deny()
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message?,
            ): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val hostContext = view?.context ?: return false
                closePopup()
                val popup = runCatching { buildPopupWebView(hostContext) }.getOrNull() ?: return false
                popupWebView = popup
                popupUrl = ""
                popupTitle = ""
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView?) {
                if (window === popupWebView) closePopup()
            }
        }

        wv.setDownloadListener { url, _, _, _, _ ->
            loading = false
            progress = 0
            if (!url.isNullOrBlank()) {
                val scheme = runCatching { Uri.parse(url).scheme?.lowercase() }.getOrNull()
                if (scheme == "https" || scheme == "http") onOpenExternal?.invoke(url)
            }
        }

        wv.loadUrl(currentUrl)
        return wv
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildPopupWebView(context: Context): WebView {
        val popup = WebView(context)
        with(popup.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            setSupportMultipleWindows(false)
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            userAgentString = resolvedUserAgent()
        }
        runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(popup, true)
        }

        popup.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                if (!request.isForMainFrame || url == "about:blank") return false
                return when (val decision = SpotifyUrl.classifyPopupNavigation(url)) {
                    SpotifyNavigation.Allow -> false
                    SpotifyNavigation.Block -> {
                        closePopup()
                        true
                    }
                    is SpotifyNavigation.UpgradeHttps -> {
                        view?.loadUrl(decision.url)
                        true
                    }
                    is SpotifyNavigation.OpenExternal -> {
                        onOpenExternal?.invoke(decision.url)
                        closePopup()
                        true
                    }
                }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (url.isNullOrBlank() || url == "about:blank") return
                when (val decision = SpotifyUrl.classifyPopupNavigation(url)) {
                    SpotifyNavigation.Allow -> popupUrl = url
                    is SpotifyNavigation.UpgradeHttps -> {
                        view?.stopLoading()
                        view?.loadUrl(decision.url)
                    }
                    is SpotifyNavigation.OpenExternal -> {
                        view?.stopLoading()
                        onOpenExternal?.invoke(decision.url)
                        closePopup()
                    }
                    SpotifyNavigation.Block -> {
                        view?.stopLoading()
                        closePopup()
                    }
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!url.isNullOrBlank()) {
                    popupUrl = url
                    if (SpotifyUrl.shouldFlushCookies(url)) flushCookies()
                }
                view?.title?.takeIf { it.isNotBlank() && it != url }?.let { popupTitle = it }
                refreshAuthState()
            }

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                if (view === popupWebView) closePopup()
                return true
            }
        }

        popup.webChromeClient = object : WebChromeClient() {
            override fun onReceivedTitle(view: WebView?, newTitle: String?) {
                if (!newTitle.isNullOrBlank()) popupTitle = newTitle
            }

            override fun onCloseWindow(window: WebView?) {
                closePopup()
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                request?.deny()
            }
        }

        return popup
    }

    private fun syncNav(view: WebView?) {
        canGoBack = view?.canGoBack() == true
        canGoForward = view?.canGoForward() == true
    }
}
