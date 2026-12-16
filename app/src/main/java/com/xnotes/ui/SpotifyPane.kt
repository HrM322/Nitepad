package com.xnotes.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

const val SPOTIFY_HOME_URL = SpotifyUrl.HOME_URL
private const val SPOTIFY_SURFACE_ARGB = 0xFF121212.toInt()

internal fun spotifyAccent(isDark: Boolean): Color =
    if (isDark) Color(0xFF1ED760) else Color(0xFF169C46)

/**
 * Holds a single live [WebView] for the Spotify Web Player (`open.spotify.com`).
 *
 * Lazily created on first open (no network traffic or memory overhead beforehand). Once [started],
 * [SpotifyKeepAliveHost] keeps the [WebView] attached offscreen whenever the visible pane is hidden
 * or replaced by ExamSIDE so playback continues uninterrupted while taking notes.
 */
@Stable
class SpotifySession {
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
    var started by mutableStateOf(false)
        private set

    internal var onOpenExternal: ((String) -> Unit)? = null
    internal var lastWidthPx: Int = 0
        private set
    internal var lastHeightPx: Int = 0
        private set

    private var webView: WebView? = null
    private var defaultUserAgent: String? = null
    private var hostToken = 0
    private var wasInteractive = false
    private var pausedByLifecycle = false

    /**
     * Returns the shared [WebView], lazily creating it with [context] (the hosting Activity), paired
     * with a monotonic token so an outgoing slot's delayed [release] cannot detach it after a newer
     * slot has claimed it. Pass [interactive] = false when parking offscreen for background playback.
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
        if (!pausedByLifecycle) wv.onResume()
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

    fun onPause() {
        pausedByLifecycle = true
        webView?.let { wv ->
            wv.onPause()
            flushCookies()
        }
    }

    fun onResume() {
        pausedByLifecycle = false
        webView?.onResume()
    }

    fun goBack() {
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
        load(SPOTIFY_HOME_URL)
    }

    fun openWebPlayerRoot() {
        load(SpotifyUrl.WEB_PLAYER_ROOT_URL)
    }

    fun toggleDesktopMode() {
        desktopMode = !desktopMode
        val wv = webView ?: return
        wv.settings.userAgentString = resolvedUserAgent()
        errorText = null
        wv.reload()
    }

    /** Stops playback and tears down the live [WebView], keeping [currentUrl] for the next open. */
    fun stopAndReset() {
        webView?.let { wv ->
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
        hostToken++
    }

    fun destroy() {
        stopAndReset()
        onOpenExternal = null
    }

    private fun load(url: String) {
        errorText = null
        currentUrl = url
        webView?.loadUrl(url)
    }

    private fun resolvedUserAgent(): String? =
        if (desktopMode) SpotifyUrl.desktopUserAgent(defaultUserAgent) else defaultUserAgent

    private fun flushCookies() {
        runCatching { CookieManager.getInstance().flush() }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildWebView(context: Context): WebView {
        val wv = WebView(context)
        defaultUserAgent = wv.settings.userAgentString
        with(wv.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            setSupportMultipleWindows(false)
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
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, false)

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
                syncNav(view)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                if (!url.isNullOrBlank()) currentUrl = url
                view?.title?.takeIf { it.isNotBlank() && it != url }?.let { title = it }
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
                if (!newTitle.isNullOrBlank()) title = newTitle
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

    private fun syncNav(view: WebView?) {
        canGoBack = view?.canGoBack() == true
        canGoForward = view?.canGoForward() == true
    }
}

/**
 * Observes Activity start/stop for [session] (pausing playback only when Nitepad leaves the screen,
 * matching [AudioPlayback]) and keeps the live [WebView] attached offscreen while [parked] so music
 * continues playing when the user hides the Spotify pane or switches to ExamSIDE.
 */
@Composable
internal fun SpotifyKeepAliveHost(
    session: SpotifySession,
    parked: Boolean,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, session) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> session.onPause()
                Lifecycle.Event.ON_START -> session.onResume()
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

    BackHandler(enabled = mounted && handleBack && session.canGoBack) { session.goBack() }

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
                    ExplorerIcon(XnotesIcons.prev, stringResource(R.string.back), enabled = session.canGoBack) { session.goBack() }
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
                    ExplorerIcon(XnotesIcons.prev, stringResource(R.string.back), enabled = session.canGoBack) { session.goBack() }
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
