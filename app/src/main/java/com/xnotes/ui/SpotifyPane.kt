package com.xnotes.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xnotes.R
import com.xnotes.platform.SpotifyPlaybackService
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

const val SPOTIFY_HOME_URL = "https://open.spotify.com/section/0JQ5DAUnp4wcj0bCb3wh3S"
private const val SPOTIFY_SURFACE_ARGB = 0xFF121212.toInt()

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
 * or replaced by ExamSIDE, and [SpotifyPlaybackService] holds a `mediaPlayback` foreground service
 * (when [backgroundPlayback] is on) so music keeps playing while switching apps or locking the screen.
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

    /**
     * Returns the shared [WebView], lazily creating it with [context] (the hosting Activity), paired
     * with a monotonic token so an outgoing slot's delayed [release] cannot detach it after a newer
     * slot has claimed it. Pass [interactive] = false when parking offscreen for playback while hidden.
     */
    internal fun acquire(context: Context, interactive: Boolean): Pair<Int, WebView> {
        val wv = webView ?: buildWebView(context).also { webView = it }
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
        wv.isFocusable = interactive
        wv.isFocusableInTouchMode = interactive
        wv.importantForAccessibility = if (interactive) {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        if (!interactive) wv.clearFocus()
        started = true
        if (!stoppedWithoutBg) wv.onResume()
        val token = ++hostToken
        return token to wv
    }

    internal fun release(token: Int) {
        if (hostToken == token) {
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
        if (started) {
            flushCookies()
            if (backgroundPlayback) {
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
        val wv = webView ?: return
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
        syncNotificationTitle()
        load(SPOTIFY_HOME_URL)
    }

    fun toggleDesktopMode() {
        desktopMode = !desktopMode
        val wv = webView ?: return
        wv.settings.userAgentString = resolvedUserAgent()
        errorText = null
        wv.reload()
    }

    fun toggleBackgroundPlayback() {
        backgroundPlayback = !backgroundPlayback
        webView?.keepAliveInBackground = backgroundPlayback
        if (started) {
            if (backgroundPlayback) {
                registerServiceBridge()
                SpotifyPlaybackService.start(appContext, title)
                SpotifyPlaybackService.setInBackground(inBackground)
            } else {
                SpotifyPlaybackService.bridge = null
                SpotifyPlaybackService.stop(appContext)
            }
        }
    }

    fun togglePlayPause() {
        val wv = webView ?: return
        if (!isOnSpotifyHost()) return
        if (backgroundPlayback && inBackground) SpotifyPlaybackService.setInBackground(true)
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
        if (backgroundPlayback && inBackground) SpotifyPlaybackService.setInBackground(true)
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
        popup.stopLoading()
        (popup.parent as? ViewGroup)?.removeView(popup)
        popup.destroy()
        flushCookies()
        refreshAuthState()
    }

    /** Stops playback, tears down the live [WebView] and service, keeping [currentUrl] for next open. */
    fun stopAndReset() {
        closePopup()
        SpotifyPlaybackService.bridge = null
        SpotifyPlaybackService.stop(appContext)
        webView?.let { wv ->
            wv.keepAliveInBackground = false
            flushCookies()
            wv.stopLoading()
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.destroy()
        }
        webView = null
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
        onOpenExternal = null
        onExternalStop = null
    }

    private fun load(url: String) {
        errorText = null
        currentUrl = url
        webView?.loadUrl(url)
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
        runCatching { CookieManager.getInstance().flush() }
    }

    private fun refreshAuthState() {
        val authed = runCatching {
            val cm = CookieManager.getInstance()
            SpotifyUrl.hasSessionCookie(
                cm.getCookie("https://open.spotify.com"),
                cm.getCookie("https://accounts.spotify.com"),
                cm.getCookie("https://spotify.com"),
            )
        }.getOrDefault(signedIn)
        if (authed != signedIn) signedIn = authed
    }

    private fun syncNotificationTitle() {
        if (started && backgroundPlayback) {
            SpotifyPlaybackService.update(appContext, title)
        }
    }

    private fun registerServiceBridge() {
        SpotifyPlaybackService.bridge = SpotifyPlaybackService.Bridge(
            onPlayPause = ::togglePlayPause,
            onNext = ::skipNext,
            onStop = {
                val external = onExternalStop
                if (external != null) external() else stopAndReset()
            },
        )
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildWebView(context: Context): SpotifyWebView {
        val wv = SpotifyWebView(context)
        wv.keepAliveInBackground = backgroundPlayback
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
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(wv, true)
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
                refreshAuthState()
                syncNotificationTitle()
                syncNav(view)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                if (!url.isNullOrBlank()) currentUrl = url
                view?.title?.takeIf { it.isNotBlank() && it != url }?.let { title = it }
                refreshAuthState()
                syncNotificationTitle()
                syncNav(view)
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    loading = false
                    progress = 0
                    errorText = error?.description?.toString()?.takeIf { it.isNotBlank() } ?: ""
                }
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress = newProgress
                if (newProgress >= 100) loading = false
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
                val popup = buildPopupWebView(hostContext)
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

        if (backgroundPlayback) {
            registerServiceBridge()
            SpotifyPlaybackService.start(appContext, title)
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
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(popup, true)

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

/**
 * Observes Activity lifecycle for [session] (flushing cookies and updating the background wake lock,
 * pausing only on `ON_STOP` when background playback is disabled) and keeps the live [WebView]
 * attached offscreen while [parked] so music continues playing when the pane is hidden or swapped
 * for ExamSIDE.
 */
@Composable
internal fun SpotifyKeepAliveHost(
    session: SpotifySession,
    parked: Boolean,
    onExternalStop: () -> Unit,
) {
    SideEffect {
        session.onExternalStop = onExternalStop
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, session) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> session.onActivityResume()
                Lifecycle.Event.ON_PAUSE -> session.onActivityPause()
                Lifecycle.Event.ON_STOP -> session.onActivityStop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (parked && session.started) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val fallbackW = constraints.maxWidth.coerceAtLeast(1)
            val fallbackH = constraints.maxHeight.coerceAtLeast(1)
            val maxDim = maxOf(fallbackW, fallbackH)
            val tokenHolder = remember { intArrayOf(0) }
            AndroidView(
                factory = { ctx ->
                    val (token, wv) = session.acquire(ctx, interactive = false)
                    tokenHolder[0] = token
                    wv
                },
                onRelease = { session.release(tokenHolder[0]) },
                modifier = Modifier
                    .alpha(0f)
                    .layout { measurable, _ ->
                        val w = (session.lastWidthPx.takeIf { it > 0 } ?: fallbackW).coerceAtMost(maxDim)
                        val h = (session.lastHeightPx.takeIf { it > 0 } ?: fallbackH).coerceAtMost(maxDim)
                        val placeable = measurable.measure(Constraints.fixed(w, h))
                        layout(0, 0) { placeable.place(-w - 64, -h - 64) }
                    },
            )
        }
    }
}

/**
 * Built-in Spotify Web Player pane (`open.spotify.com`).
 * Used full-screen from the Home sidebar ([compactPane] = false) and docked beside an open note
 * ([compactPane] = true) while studying.
 */
@Composable
internal fun SpotifyPane(
    session: SpotifySession,
    compactPane: Boolean,
    sidebarOpen: Boolean = true,
    onShowSidebar: () -> Unit = {},
    onListenWithNote: (() -> Unit)? = null,
    onSwapSides: (() -> Unit)? = null,
    onExpand: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    onStopAndClose: () -> Unit,
    onMessage: (String) -> Unit,
    mounted: Boolean = true,
    handleBack: Boolean = !compactPane,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val accent = spotifyAccent(palette.isDark)

    // Ask once on Android 13+ so the ongoing playback controls notification can be shown.
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(mounted, session.backgroundPlayback) {
        if (mounted && session.backgroundPlayback && !session.notificationPrompted &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            session.notificationPrompted = true
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun openExternal(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            onMessage(context.getString(R.string.examside_open_failed))
        }
    }

    fun copyCurrentLink() {
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return@runCatching
            cm.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.spotify), session.currentUrl))
            onMessage(context.getString(R.string.examside_link_copied))
        }
    }

    SideEffect {
        if (mounted) {
            session.onOpenExternal = ::openExternal
        }
    }

    BackHandler(enabled = mounted && handleBack && session.canHandleBack) { session.goBack() }

    val frameShape = MaterialTheme.shapes.large
    val surfaceColor = Color(SPOTIFY_SURFACE_ARGB)
    val containerModifier = if (compactPane) {
        modifier.fillMaxSize().background(surfaceColor)
    } else {
        modifier
            .fillMaxSize()
            .clip(frameShape)
            .background(surfaceColor)
            .border(1.dp, palette.border.toComposeColor(), frameShape)
    }
    val headerBg = (if (compactPane) palette.panel else palette.menuBg).toComposeColor()
    val headerHeight = if (compactPane) 44.dp else 54.dp

    Column(containerModifier) {
        BoxWithConstraints(Modifier.fillMaxWidth().background(headerBg)) {
            val width = maxWidth
            val showForward = if (compactPane) width >= 360.dp else width >= 480.dp
            val showHome = !compactPane && width >= 540.dp
            val showLoginPill = !compactPane && !session.signedIn && !session.isOnAuthPage && width >= 460.dp
            val showListenLabel = width >= 400.dp
            val showTitle = !compactPane || width >= 260.dp
            val showSwap = compactPane && onSwapSides != null && width >= 330.dp
            val showExpand = compactPane && onExpand != null && width >= 390.dp
            var menuOpen by remember { mutableStateOf(false) }

            Row(
                Modifier
                    .fillMaxWidth()
                    .height(headerHeight)
                    .padding(horizontal = if (compactPane) 4.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!compactPane && !sidebarOpen) {
                    Tooltip(stringResource(R.string.show_sidebar)) {
                        IconButton(onClick = onShowSidebar, modifier = Modifier.size(40.dp)) {
                            Icon(
                                XnotesIcons.menu,
                                stringResource(R.string.show_sidebar),
                                tint = palette.text.toComposeColor(),
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
                if (compactPane) {
                    ExplorerIcon(XnotesIcons.prev, stringResource(R.string.back), enabled = session.canHandleBack) { session.goBack() }
                    if (showForward) {
                        ExplorerIcon(XnotesIcons.next, stringResource(R.string.examside_forward), enabled = session.canGoForward) { session.goForward() }
                    }
                    ExplorerIcon(
                        if (session.loading) XnotesIcons.close else XnotesIcons.rotateRight,
                        stringResource(if (session.loading) R.string.examside_stop else R.string.examside_reload),
                    ) { session.reloadOrStop() }
                } else {
                    Spacer(Modifier.width(if (!sidebarOpen) 2.dp else 8.dp))
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(MaterialTheme.shapes.small)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            XnotesIcons.headphones,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                }

                if (showTitle) {
                    Column(
                        Modifier.weight(1f).padding(horizontal = if (compactPane) 4.dp else 0.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = session.title.ifBlank { stringResource(R.string.spotify) },
                            color = palette.text.toComposeColor(),
                            fontSize = if (compactPane) 13.5.sp else 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!compactPane) {
                            Text(
                                text = SpotifyUrl.displayLocation(session.currentUrl),
                                color = palette.textDim.toComposeColor(),
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }

                if (!compactPane) {
                    ExplorerIcon(XnotesIcons.prev, stringResource(R.string.back), enabled = session.canHandleBack) { session.goBack() }
                    if (showForward) {
                        ExplorerIcon(XnotesIcons.next, stringResource(R.string.examside_forward), enabled = session.canGoForward) { session.goForward() }
                    }
                    ExplorerIcon(
                        if (session.loading) XnotesIcons.close else XnotesIcons.rotateRight,
                        stringResource(if (session.loading) R.string.examside_stop else R.string.examside_reload),
                    ) { session.reloadOrStop() }
                    if (showHome) {
                        ExplorerIcon(XnotesIcons.home, stringResource(R.string.spotify_home)) { session.goHome() }
                    }
                    if (showLoginPill) {
                        Spacer(Modifier.width(4.dp))
                        Row(
                            Modifier
                                .height(34.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.14f))
                                .border(1.dp, accent.copy(alpha = 0.34f), CircleShape)
                                .clickable(role = Role.Button, onClick = session::openLogin)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.spotify_login),
                                color = accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                    onListenWithNote?.let { listen ->
                        Spacer(Modifier.width(4.dp))
                        val listenDesc = stringResource(R.string.spotify_listen_with_note)
                        Tooltip(listenDesc) {
                            Row(
                                Modifier
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(palette.selectionBackground.toComposeColor())
                                    .clickable(role = Role.Button, onClick = listen)
                                    .padding(horizontal = if (showListenLabel) 12.dp else 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    XnotesIcons.split,
                                    contentDescription = if (showListenLabel) null else listenDesc,
                                    tint = palette.selectionForeground.toComposeColor(),
                                    modifier = Modifier.size(16.dp),
                                )
                                if (showListenLabel) {
                                    Text(
                                        stringResource(R.string.spotify_listen),
                                        color = palette.selectionForeground.toComposeColor(),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    if (showSwap) {
                        ExplorerIcon(XnotesIcons.swapSides, stringResource(R.string.examside_swap_sides)) { onSwapSides?.invoke() }
                    }
                    if (showExpand) {
                        ExplorerIcon(XnotesIcons.fullscreen, stringResource(R.string.examside_expand)) { onExpand?.invoke() }
                    }
                }

                Box {
                    ExplorerIcon(XnotesIcons.more, stringResource(R.string.more)) { menuOpen = true }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (!showForward) {
                            MenuItem(stringResource(R.string.examside_forward), XnotesIcons.next, enabled = session.canGoForward) {
                                menuOpen = false; session.goForward()
                            }
                        }
                        if (!showHome) {
                            MenuItem(stringResource(R.string.spotify_home), XnotesIcons.home) {
                                menuOpen = false; session.goHome()
                            }
                        }
                        MenuItem(stringResource(R.string.spotify_web_home), XnotesIcons.headphones) {
                            menuOpen = false; session.openWebPlayerRoot()
                        }
                        if (session.signedIn) {
                            MenuItem(stringResource(R.string.spotify_account), XnotesIcons.lock) {
                                menuOpen = false; session.openAccount()
                            }
                        } else if (!showLoginPill) {
                            MenuItem(stringResource(R.string.spotify_login), XnotesIcons.lock) {
                                menuOpen = false; session.openLogin()
                            }
                        }
                        MenuDivider()
                        MenuItem(
                            stringResource(if (session.backgroundPlayback) R.string.spotify_bg_on else R.string.spotify_bg_off),
                            if (session.backgroundPlayback) XnotesIcons.check else XnotesIcons.pause,
                        ) {
                            menuOpen = false; session.toggleBackgroundPlayback()
                        }
                        MenuItem(
                            stringResource(if (session.desktopMode) R.string.spotify_mobile_site else R.string.spotify_desktop_site),
                            if (session.desktopMode) XnotesIcons.smartphone else XnotesIcons.monitor,
                        ) {
                            menuOpen = false; session.toggleDesktopMode()
                        }
                        if (compactPane && onSwapSides != null && !showSwap) {
                            MenuItem(stringResource(R.string.examside_swap_sides), XnotesIcons.swapSides) {
                                menuOpen = false; onSwapSides()
                            }
                        }
                        if (compactPane && onExpand != null && !showExpand) {
                            MenuItem(stringResource(R.string.examside_expand), XnotesIcons.fullscreen) {
                                menuOpen = false; onExpand()
                            }
                        }
                        MenuDivider()
                        MenuItem(stringResource(R.string.examside_open_browser), XnotesIcons.externalLink) {
                            menuOpen = false; openExternal(session.currentUrl)
                        }
                        MenuItem(stringResource(R.string.examside_copy_link), XnotesIcons.copy) {
                            menuOpen = false; copyCurrentLink()
                        }
                        if (session.signedIn) {
                            MenuItem(stringResource(R.string.spotify_sign_out), XnotesIcons.unlock) {
                                menuOpen = false; session.signOut()
                            }
                        }
                        MenuDivider()
                        MenuItem(stringResource(R.string.spotify_stop_close), XnotesIcons.stop) {
                            menuOpen = false; onStopAndClose()
                        }
                    }
                }

                if (compactPane && onClose != null) {
                    ExplorerIcon(XnotesIcons.close, stringResource(R.string.spotify_hide)) { onClose() }
                }
            }
        }

        // Hairline separator with slim loading progress bar overlaid along its edge.
        Box(Modifier.fillMaxWidth().height(2.dp).background(palette.border.toComposeColor().copy(alpha = 0.65f))) {
            if (session.loading) {
                val target = (session.progress / 100f).coerceIn(0.08f, 1f)
                val fraction by animateFloatAsState(target, tween(160), label = "spotifyProgress")
                Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(accent))
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth().background(surfaceColor)) {
            if (mounted) {
                val tokenHolder = remember { intArrayOf(0) }
                AndroidView(
                    factory = { ctx ->
                        val (token, wv) = session.acquire(ctx, interactive = true)
                        tokenHolder[0] = token
                        wv
                    },
                    onRelease = { session.release(tokenHolder[0]) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            val err = session.errorText
            if (err != null) {
                SpotifyErrorOverlay(
                    detail = err,
                    accent = accent,
                    onRetry = session::reloadOrStop,
                    onOpenBrowser = { openExternal(session.currentUrl) },
                )
            }
            val popup = session.popupWebView
            if (mounted && popup != null) {
                SpotifyPopupOverlay(
                    popup = popup,
                    title = session.popupTitle,
                    url = session.popupUrl,
                    onClose = session::closePopup,
                )
            }
        }
    }
}

@Composable
private fun SpotifyPopupOverlay(
    popup: WebView,
    title: String,
    url: String,
    onClose: () -> Unit,
) {
    val palette = LocalPalette.current
    val shape = MaterialTheme.shapes.medium
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .padding(12.dp),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(palette.desk.toComposeColor())
                .border(1.dp, palette.border.toComposeColor(), shape),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(palette.menuBg.toComposeColor())
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    XnotesIcons.lock,
                    contentDescription = null,
                    tint = palette.textDim.toComposeColor(),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = title.ifBlank { SpotifyUrl.displayLocation(url).ifBlank { stringResource(R.string.spotify_login) } },
                    color = palette.text.toComposeColor(),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                ExplorerIcon(XnotesIcons.close, stringResource(R.string.cancel)) { onClose() }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border.toComposeColor()))
            key(popup) {
                AndroidView(
                    factory = {
                        (popup.parent as? ViewGroup)?.removeView(popup)
                        popup.layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        popup
                    },
                    onRelease = { (popup.parent as? ViewGroup)?.removeView(popup) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SpotifyErrorOverlay(
    detail: String,
    accent: Color,
    onRetry: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val palette = LocalPalette.current
    Column(
        Modifier
            .fillMaxSize()
            .background(palette.desk.toComposeColor())
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                XnotesIcons.headphones,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.spotify_error_title),
            color = palette.text.toComposeColor(),
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.spotify_error_body),
            color = palette.textDim.toComposeColor(),
            fontSize = 13.5.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )
        if (detail.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                detail,
                color = palette.textDim.toComposeColor().copy(alpha = 0.75f),
                fontSize = 11.5.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 320.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(palette.selectionBackground.toComposeColor())
                    .clickable(role = Role.Button, onClick = onRetry)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.examside_retry),
                    color = palette.selectionForeground.toComposeColor(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Box(
                Modifier
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(Color.Transparent)
                    .border(1.dp, palette.border.toComposeColor(), CircleShape)
                    .clickable(role = Role.Button, onClick = onOpenBrowser)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.examside_open_browser),
                    color = palette.text.toComposeColor(),
                    fontSize = 14.sp,
                )
            }
        }
    }
}
