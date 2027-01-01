package com.slaytercitytv.slaytube.ui

import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.util.Rational
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.slaytercitytv.slaytube.ui.browser.BrowserAudioService
import com.slaytercitytv.slaytube.ui.browser.BrowserMedia
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import android.Manifest
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.view.animation.AnticipateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.engine.Engine
import com.slaytercitytv.slaytube.ui.theme.LocalLightTheme
import com.slaytercitytv.slaytube.ui.theme.SlayTheme
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.Links
import com.slaytercitytv.slaytube.util.LocaleHelper

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()
    private var pendingPaste = false

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // animacja powitania tylko przy starcie z ikony
        val animScale = runCatching {
            android.provider.Settings.Global.getFloat(contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        val showIntro = savedInstanceState == null && Settings.current.introAnim && animScale > 0f &&
            (intent?.action == null || intent?.action == Intent.ACTION_MAIN) && intent?.getIntExtra(EXTRA_TAB, -1) == -1
        // splash: kryształ na ciemnym tle, znika po starcie silnika (max 1,2 s)
        val splash = installSplashScreen()
        val started = SystemClock.uptimeMillis()
        splash.setKeepOnScreenCondition {
            Engine.state.value == Engine.State.Initializing && SystemClock.uptimeMillis() - started < 1200
        }
        splash.setOnExitAnimationListener { provider ->
            if (showIntro) {
                // dalej przejmuje animacja powitania z logo na środku, więc tylko krótkie przenikanie
                provider.view.animate().alpha(0f).setDuration(180).withEndAction { provider.remove() }.start()
                return@setOnExitAnimationListener
            }
            val icon: View? = runCatching { provider.iconView }.getOrNull()
            val root = provider.view
            val set = AnimatorSet()
            val fade = ObjectAnimator.ofFloat(root, View.ALPHA, 1f, 0f).setDuration(380)
            if (icon != null) {
                val sx = ObjectAnimator.ofFloat(icon, View.SCALE_X, 1f, 1.6f).setDuration(380)
                val sy = ObjectAnimator.ofFloat(icon, View.SCALE_Y, 1f, 1.6f).setDuration(380)
                set.playTogether(sx, sy, fade)
            } else {
                set.play(fade)
            }
            set.interpolator = AnticipateInterpolator(0.6f)
            set.doOnEnd { provider.remove() }
            set.start()
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (savedInstanceState == null) handleIntent(intent)
        watchBrowserMedia()
        setContent {
            SlayTheme {
                // ikony status bara pod motyw
                val light = LocalLightTheme.current
                LaunchedEffect(light) {
                    val style = if (light) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    else SystemBarStyle.dark(Color.TRANSPARENT)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                }
                // flaga działa tylko dla widocznego okna, więc w tle ekran i tak zgaśnie
                val keepOn = Settings.state.collectAsState().value.keepScreenOn
                LaunchedEffect(keepOn) {
                    if (keepOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                var intro by rememberSaveable { mutableStateOf(showIntro) }
                Box(Modifier.fillMaxSize()) {
                    AppRoot(vm)
                    if (intro) IntroOverlay(onDone = { intro = false })
                }
            }
        }
    }

    // --- film z przeglądarki po wyjściu z aplikacji ---

    private fun pipParams(): PictureInPictureParams {
        // proporcje okna jak filmu, w granicach Androida
        val r = BrowserMedia.rect
        val ratio = if (r != null) (r.w / r.h).coerceIn(0.42f, 2.38f) else 16f / 9f
        val b = PictureInPictureParams.Builder().setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
        val toggle = BrowserAudioService.action(this, BrowserAudioService.ACTION_TOGGLE)
        val playing = BrowserMedia.playing.value
        b.setActions(
            listOf(
                RemoteAction(
                    Icon.createWithResource(this, if (playing) R.drawable.ic_pip_pause else R.drawable.ic_pip_play),
                    L.s(if (playing) R.string.pip_pause else R.string.pip_play),
                    L.s(if (playing) R.string.pip_pause else R.string.pip_play),
                    toggle,
                )
            )
        )
        // Android 12+: samo przechodzi w małe okno przy wyjściu do ekranu głównego
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(BrowserMedia.canPip).setSeamlessResizeEnabled(true)
        return b.build()
    }

    private fun watchBrowserMedia() {
        lifecycleScope.launch {
            // tylko kształt filmu, przewijanie strony nie zmienia parametrów
            val shape = BrowserMedia.videoRect.map { r -> r?.let { (it.w / it.h * 20).toInt() } }.distinctUntilChanged()
            combine(BrowserMedia.playing, BrowserMedia.tabVisible, Settings.state, shape) { _, _, _, _ -> Unit }.collect {
                runCatching { setPictureInPictureParams(pipParams()) }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && BrowserMedia.canPip) {
            runCatching { enterPictureInPictureMode(pipParams()) }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        BrowserMedia.inPip.value = isInPictureInPictureMode
        // zamknięte małe okno: bez opcji dźwięku w tle film staje
        if (!isInPictureInPictureMode && !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && !Settings.current.browserAudio) {
            BrowserMedia.pause()
            BrowserAudioService.stop(this)
        }
    }

    override fun onPause() {
        super.onPause()
        // usługa startuje, póki okno jeszcze jest widoczne, inaczej Android jej nie pozwoli
        if (BrowserMedia.keepAudio || BrowserMedia.canPip) BrowserAudioService.start(this)
    }

    override fun onResume() {
        super.onResume()
        BrowserAudioService.stop(this)
    }

    override fun onStart() {
        super.onStart()
        // rozgrzewam silnik, żeby pierwsza analiza po powrocie była szybka
        com.slaytercitytv.slaytube.engine.EngineHost.warmUp()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val tab = intent.getIntExtra(EXTRA_TAB, -1)
        if (tab >= 0) vm.tab = tab
        if (intent.getBooleanExtra(EXTRA_LIBRARY_DOWNLOADS, false)) vm.libraryTab = LIBRARY_DOWNLOADS
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
                val url = Links.extract(text) ?: return
                vm.tab = TAB_HOME
                vm.openSheet(url)
            }
            Intent.ACTION_VIEW -> {
                val url = intent.dataString ?: return
                vm.tab = TAB_HOME
                vm.openSheet(url)
            }
            ACTION_PASTE_DOWNLOAD -> {
                // schowek dopiero jak okno ma focus
                vm.tab = TAB_HOME
                pendingPaste = true
                if (hasWindowFocus()) consumePaste()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && pendingPaste) consumePaste()
    }

    private fun consumePaste() {
        pendingPaste = false
        val text = runCatching {
            getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        }.getOrNull()
        val url = text?.let { Links.extract(it) }
        if (url != null) vm.openSheet(url) else vm.toast(L.s(R.string.clipboard_no_link))
    }

    companion object {
        const val EXTRA_TAB = "tab"
        const val EXTRA_LIBRARY_DOWNLOADS = "library_downloads"
        const val ACTION_PASTE_DOWNLOAD = "com.slaytercitytv.slaytube.PASTE_DOWNLOAD"

        const val TAB_HOME = 0
        const val TAB_BROWSER = 1
        const val TAB_NEW = 2
        const val TAB_LIBRARY = 3
        const val TAB_SETTINGS = 4

        const val LIBRARY_DOWNLOADS = 0
    }
}
