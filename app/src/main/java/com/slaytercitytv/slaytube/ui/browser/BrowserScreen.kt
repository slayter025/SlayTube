package com.slaytercitytv.slaytube.ui.browser

import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slaytercitytv.slaytube.data.Settings
import kotlinx.coroutines.delay
import com.slaytercitytv.slaytube.engine.EngineHost
import com.slaytercitytv.slaytube.sites.Sites
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.ui.MainViewModel
import com.slaytercitytv.slaytube.ui.components.GradientProgress
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.Links

private const val HOME = "https://m.youtube.com/"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(vm: MainViewModel, visible: Boolean) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(HOME) }
    var title by remember { mutableStateOf("YouTube") }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var showGoTo by remember { mutableStateOf(false) }
    // przycisk Pobierz: YT od razu, inne strony jak silnik zna adres (sprawdza bez internetu)
    var downloadable by remember { mutableStateOf(false) }
    LaunchedEffect(currentUrl) {
        downloadable = Links.isDownloadable(currentUrl)
        if (!downloadable && !Sites.isYouTube(currentUrl) && currentUrl.startsWith("http")) {
            delay(400)
            downloadable = EngineHost.match(currentUrl, wait = true) != null
        }
    }

    LaunchedEffect(vm.browserRequest, webView) {
        val req = vm.browserRequest
        val wv = webView
        if (req != null && wv != null) {
            wv.loadUrl(req)
            vm.browserRequest = null
        }
    }

    val inPip by BrowserMedia.inPip.collectAsStateWithLifecycle()
    LaunchedEffect(visible) { BrowserMedia.tabVisible.value = visible }
    LaunchedEffect(title) { BrowserMedia.title = title }

    // wyjście z aplikacji: pauza, chyba że film ma grać w tle
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP && !BrowserMedia.inPip.value && !Settings.current.browserAudio) {
                webView?.evaluateJavascript(BrowserMedia.PAUSE, null)
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(visible, webView) {
        val wv = webView ?: return@LaunchedEffect
        if (visible) wv.onResume() else {
            wv.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){v.pause()})", null)
            wv.onPause()
        }
    }

    BackHandler(enabled = visible && customView != null) {
        customCallback?.onCustomViewHidden()
        customView = null
        customCallback = null
    }
    BackHandler(enabled = visible && customView == null && canGoBack) { webView?.goBack() }

    DisposableEffect(Unit) {
        onDispose {
            BrowserMedia.runJs = null
            BrowserMedia.playing.value = false
            BrowserMedia.tabVisible.value = false
            webView?.apply {
                stopLoading()
                destroy()
            }
            webView = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // toolbar, w małym oknie ukryty
            if (!inPip) Row(
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { webView?.goBack() }, enabled = canGoBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, L.s(R.string.cd_back))
                }
                IconButton(onClick = { webView?.goForward() }, enabled = canGoForward) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, L.s(R.string.cd_forward))
                }
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { showGoTo = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(14.dp), tint = Brand.Green)
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(
                            title, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            currentUrl.removePrefix("https://"), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = { webView?.reload() }) { Icon(Icons.Rounded.Refresh, L.s(R.string.cd_refresh)) }
                IconButton(onClick = { webView?.loadUrl(HOME) }) { Icon(Icons.Rounded.Home, L.s(R.string.cd_home)) }
            }
            if (inPip) Unit else if (progress in 1..99) {
                GradientProgress(progress / 100f, height = 2.dp)
            } else {
                Spacer(Modifier.height(2.dp))
            }

            AndroidView(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pipFit(inPip),
                factory = { ctx ->
                    SlayWebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.setSupportZoom(false)
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        // adblock przed startem kodu YT (jeśli WebView to umie)
                        val earlySupported = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                            runCatching {
                                WebViewCompat.addDocumentStartJavaScript(
                                    this, AdBlock.earlyScript, setOf("https://*.youtube.com", "https://youtube.com")
                                )
                                WebViewCompat.addDocumentStartJavaScript(this, BrowserMedia.SCRIPT, setOf("*"))
                            }
                        }
                        // stan odtwarzania do małego okna i grania w tle
                        addJavascriptInterface(BrowserMedia.Bridge(), "SlayBridge")
                        val wv = this
                        BrowserMedia.runJs = { code -> wv.evaluateJavascript(code, null) }

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView,
                                request: WebResourceRequest,
                            ): WebResourceResponse? =
                                if (AdBlock.shouldBlock(request.url)) AdBlock.emptyResponse() else null

                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val scheme = request.url.scheme ?: return true
                                // nie puszczam przekierowań do apki YT (intent://, vnd.youtube://)
                                return scheme != "http" && scheme != "https"
                            }

                            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                if (!earlySupported && Sites.isYouTube(url)) view.evaluateJavascript(AdBlock.earlyScript, null)
                                if (!earlySupported) view.evaluateJavascript(BrowserMedia.SCRIPT, null)
                                url?.let { currentUrl = it }
                            }

                            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                                // skrypt adblocka jest pod YT, na innych stronach tylko blokada serwerów reklam
                                if (Sites.isYouTube(url)) view.evaluateJavascript(AdBlock.script, null)
                                url?.let { currentUrl = it }
                                canGoBack = view.canGoBack()
                                canGoForward = view.canGoForward()
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                if (Sites.isYouTube(url)) view.evaluateJavascript(AdBlock.script, null)
                                if (!earlySupported) view.evaluateJavascript(BrowserMedia.SCRIPT, null)
                                canGoBack = view.canGoBack()
                                canGoForward = view.canGoForward()
                                view.title?.let { if (it.isNotBlank()) title = it }
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) {
                                progress = newProgress
                            }

                            override fun onReceivedTitle(view: WebView, t: String?) {
                                if (!t.isNullOrBlank()) title = t
                            }

                            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                                customView = view
                                customCallback = callback
                            }

                            override fun onHideCustomView() {
                                customView = null
                                customCallback = null
                            }
                        }
                        loadUrl(HOME)
                        webView = this
                    }
                },
                update = { it.visibility = if (visible) View.VISIBLE else View.INVISIBLE },
            )
        }

        AnimatedVisibility(
            visible = visible && !inPip && customView == null && downloadable,
            enter = scaleIn() + fadeIn(),
            exit = scaleOut() + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
        ) {
            Row(
                Modifier
                    .shadow(16.dp, RoundedCornerShape(50), ambientColor = Brand.Red, spotColor = Brand.Red)
                    .clip(RoundedCornerShape(50))
                    .background(Brand.horizontal)
                    .clickable {
                        webView?.evaluateJavascript(
                            "document.querySelectorAll('video').forEach(function(v){v.pause()})", null
                        )
                        vm.openSheet(currentUrl)
                    }
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Download, null, tint = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(L.s(R.string.action_download), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        if (showGoTo) {
            GoToDialog(
                current = currentUrl,
                onGo = { url ->
                    showGoTo = false
                    webView?.loadUrl(url)
                },
                onDismiss = { showGoTo = false },
            )
        }

        // fullscreen z playera strony
        val cv = customView
        if (visible && cv != null) {
            key(cv) {
                AndroidView(
                    factory = { cv },
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                )
            }
        }
    }
}

/** małe okno: pełny WebView pomniejszony do filmu, YouTube nie przebudowuje odtwarzacza */
@Composable
private fun Modifier.pipFit(inPip: Boolean): Modifier {
    // nie stan, zapis w pomiarze nie może wywołać kolejnego
    val full = remember { arrayOf(IntSize.Zero) }
    val pip by rememberUpdatedState(inPip)
    return this
        .clipToBounds()
        .layout { measurable, constraints ->
            val size = full[0]
            if (!pip || size == IntSize.Zero) {
                val p = measurable.measure(constraints)
                full[0] = IntSize(p.width, p.height)
                return@layout layout(p.width, p.height) { p.place(0, 0) }
            }
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val p = measurable.measure(Constraints.fixed(size.width, size.height))
            val r = BrowserMedia.rect
            // piksele CSS strony na piksele widoku
            val k = if (r != null) size.width / r.viewport else 1f
            val rx = (r?.x ?: 0f) * k
            val ry = (r?.y ?: 0f) * k
            val rw = r?.w?.times(k) ?: size.width.toFloat()
            val rh = r?.h?.times(k) ?: size.height.toFloat()
            val s = minOf(w / rw, h / rh)
            layout(w, h) {
                p.placeWithLayer(0, 0) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = s
                    scaleY = s
                    translationX = (w - rw * s) / 2f - rx * s
                    translationY = (h - rh * s) / 2f - ry * s
                }
            }
        }
}
