package com.slaytercitytv.slaytube.ui.player

import android.app.PendingIntent
import androidx.core.net.toUri
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.player.PlaybackService
import com.slaytercitytv.slaytube.ui.theme.SlayTheme
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.LocaleHelper

@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val controller = mutableStateOf<MediaController?>(null)
    private val inPip = mutableStateOf(false)
    private var pipReceiver: BroadcastReceiver? = null

    private val pipSupported: Boolean by lazy {
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = updatePipParams()
        override fun onVideoSizeChanged(videoSize: VideoSize) = updatePipParams()
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = updatePipParams()
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        controllerFuture = future
        future.addListener({
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            c.addListener(listener)
            controller.value = c
            if (savedInstanceState == null) loadFromIntent(intent, c)
            updatePipParams()
        }, ContextCompat.getMainExecutor(this))

        registerPipReceiver()
        onBackPressedDispatcher.addCallback(this) { closePlayer() }

        setContent {
            SlayTheme(forceDark = true) {
                PlayerScreen(
                    player = controller.value,
                    inPip = inPip.value,
                    pipAvailable = pipSupported,
                    onClose = ::closePlayer,
                    onPip = ::enterPip,
                    onRotate = ::toggleRotation,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        controller.value?.let { loadFromIntent(intent, it) }
    }

    /** ładuje pliki albo strumień, bez danych w intencie tylko pokazuje co gra */
    private fun loadFromIntent(intent: Intent, c: MediaController) {
        val uris = intent.getStringArrayListExtra(EXTRA_URIS) ?: return
        if (uris.isEmpty()) return
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val artist = intent.getStringExtra(EXTRA_ARTIST)
        val artwork = intent.getStringExtra(EXTRA_ARTWORK)
        val names = intent.getStringArrayListExtra(EXTRA_NAMES)
        val artists = intent.getStringArrayListExtra(EXTRA_ARTISTS)
        val artworks = intent.getStringArrayListExtra(EXTRA_ARTWORKS)
        val audio = intent.getBooleanExtra(EXTRA_AUDIO, false)
        // playlista może mieszać muzykę i filmy, wtedy rodzaj jest osobno dla każdej pozycji
        val audios = intent.getBooleanArrayExtra(EXTRA_AUDIOS)
        val audioStream = intent.getStringExtra(EXTRA_AUDIO_STREAM)
        val ua = intent.getStringExtra(EXTRA_UA)
        val start = intent.getIntExtra(EXTRA_START, 0).coerceIn(0, uris.size - 1)
        val shuffle = intent.getBooleanExtra(EXTRA_SHUFFLE, false)

        val items = uris.mapIndexed { i, u ->
            val itemTitle = names?.getOrNull(i)?.takeIf { it.isNotBlank() } ?: title
            val itemArtist = artists?.getOrNull(i)?.takeIf { it.isNotBlank() } ?: artist
            val itemArt = artworks?.getOrNull(i)?.takeIf { it.isNotBlank() } ?: artwork
            val extras = Bundle().apply {
                if (i == 0 && audioStream != null) putString(PlaybackService.EXTRA_AUDIO_URI, audioStream)
                if (ua != null) putString(PlaybackService.EXTRA_USER_AGENT, ua)
            }
            MediaItem.Builder()
                .setMediaId("$i:$u")
                .setUri(u)
                .setRequestMetadata(
                    MediaItem.RequestMetadata.Builder().setMediaUri(u.toUri()).setExtras(extras).build()
                )
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(itemTitle)
                        .setArtist(itemArtist)
                        .setArtworkUri(itemArt?.toUri())
                        .setExtras(bundleOf(PlaybackService.EXTRA_IS_AUDIO to (audios?.getOrNull(i) ?: audio)))
                        .build()
                )
                .build()
        }
        c.shuffleModeEnabled = shuffle
        c.setMediaItems(items, if (shuffle) 0 else start, 0L)
        c.prepare()
        c.play()
        intent.removeExtra(EXTRA_URIS)
    }

    private fun isAudioItem(): Boolean {
        val c = controller.value ?: return false
        val extras = c.currentMediaItem?.mediaMetadata?.extras ?: c.mediaMetadata.extras
        if (extras != null && extras.containsKey(PlaybackService.EXTRA_IS_AUDIO)) {
            return extras.getBoolean(PlaybackService.EXTRA_IS_AUDIO)
        }
        return c.videoSize.width == 0
    }

    private fun closePlayer() {
        val c = controller.value
        if (c != null && !(isAudioItem() && Settings.current.backgroundPlay && c.isPlaying)) {
            c.stop()
            c.clearMediaItems()
        }
        finish()
    }

    private fun toggleRotation() {
        requestedOrientation = if (resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    // --- PiP ---

    private fun canPip(): Boolean {
        val c = controller.value ?: return false
        return pipSupported && Settings.current.pip && !isAudioItem() && c.mediaItemCount > 0
    }

    private fun pipParams(): PictureInPictureParams {
        val c = controller.value
        val b = PictureInPictureParams.Builder()
        val vs = c?.videoSize
        if (vs != null && vs.width > 0 && vs.height > 0) {
            val w = (vs.width * vs.pixelWidthHeightRatio).coerceAtLeast(1f)
            val ratio = (w / vs.height).coerceIn(1f / 2.39f, 2.39f)
            b.setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
        }
        val playing = c?.isPlaying == true
        b.setActions(
            listOf(
                remoteAction(R.drawable.ic_pip_rewind, L.s(R.string.pip_rewind), PIP_REWIND),
                if (playing) remoteAction(R.drawable.ic_pip_pause, L.s(R.string.pip_pause), PIP_TOGGLE)
                else remoteAction(R.drawable.ic_pip_play, L.s(R.string.pip_play), PIP_TOGGLE),
                remoteAction(R.drawable.ic_pip_forward, L.s(R.string.pip_forward), PIP_FORWARD),
            )
        )
        if (Build.VERSION.SDK_INT >= 31) {
            b.setAutoEnterEnabled(canPip() && playing)
            b.setSeamlessResizeEnabled(true)
        }
        return b.build()
    }

    private fun remoteAction(icon: Int, title: String, code: Int): RemoteAction {
        val pi = PendingIntent.getBroadcast(
            this, code,
            Intent(ACTION_PIP).setPackage(packageName).putExtra(EXTRA_PIP_CODE, code),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return RemoteAction(Icon.createWithResource(this, icon), title, title, pi)
    }

    private fun updatePipParams() {
        if (!pipSupported) return
        runCatching { setPictureInPictureParams(pipParams()) }
    }

    private fun enterPip() {
        if (!canPip()) return
        try {
            enterPictureInPictureMode(pipParams())
        } catch (e: Exception) {
            android.util.Log.w("SlayTube", "PiP niedostępne", e)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // od Androida 12 PiP wchodzi sam (setAutoEnterEnabled)
        if (Build.VERSION.SDK_INT < 31 && controller.value?.isPlaying == true) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip.value = isInPictureInPictureMode
        if (!isInPictureInPictureMode && lifecycle.currentState == Lifecycle.State.CREATED) {
            // user zamknął okienko PiP
            controller.value?.pause()
            finishAndRemoveTask()
        }
    }

    override fun onStop() {
        super.onStop()
        if (isInPictureInPictureMode || isFinishing) return
        // wyjście bez PiP: gramy dalej tylko z włączonym odtwarzaniem w tle
        if (!Settings.current.backgroundPlay) controller.value?.pause()
    }

    private fun registerPipReceiver() {
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val c = controller.value ?: return
                when (intent.getIntExtra(EXTRA_PIP_CODE, 0)) {
                    PIP_REWIND -> c.seekBack()
                    PIP_FORWARD -> c.seekForward()
                    PIP_TOGGLE -> if (c.isPlaying) c.pause() else c.play()
                }
            }
        }
        ContextCompat.registerReceiver(this, r, IntentFilter(ACTION_PIP), ContextCompat.RECEIVER_NOT_EXPORTED)
        pipReceiver = r
    }

    override fun onDestroy() {
        pipReceiver?.let { runCatching { unregisterReceiver(it) } }
        controller.value?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_URIS = "uris"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_ARTIST = "artist"
        private const val EXTRA_ARTWORK = "artwork"
        private const val EXTRA_NAMES = "names"
        private const val EXTRA_ARTISTS = "artists"
        private const val EXTRA_ARTWORKS = "artworks"
        private const val EXTRA_START = "start"
        private const val EXTRA_SHUFFLE = "shuffle"
        private const val EXTRA_AUDIO = "audio"
        private const val EXTRA_AUDIOS = "audios"
        private const val EXTRA_AUDIO_STREAM = "audio_stream"
        private const val EXTRA_UA = "ua"
        private const val ACTION_PIP = "com.slaytercitytv.slaytube.PIP"
        private const val EXTRA_PIP_CODE = "code"
        private const val PIP_REWIND = 1
        private const val PIP_TOGGLE = 2
        private const val PIP_FORWARD = 3

        /** intencja na pliki z telefonu (widżety też tego używają) */
        fun filesIntent(
            context: Context,
            uris: List<String>,
            title: String,
            artist: String?,
            artwork: String?,
            audio: Boolean,
            names: List<String>? = null,
            artists: List<String>? = null,
            artworks: List<String?>? = null,
            start: Int = 0,
            shuffle: Boolean = false,
            audios: List<Boolean>? = null,
        ): Intent {
            val i = Intent(context, PlayerActivity::class.java)
                .putStringArrayListExtra(EXTRA_URIS, ArrayList(uris))
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_ARTIST, artist)
                .putExtra(EXTRA_ARTWORK, artwork)
                .putExtra(EXTRA_AUDIO, audio)
                .putExtra(EXTRA_START, start)
                .putExtra(EXTRA_SHUFFLE, shuffle)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (names != null) i.putStringArrayListExtra(EXTRA_NAMES, ArrayList(names))
            if (artists != null) i.putStringArrayListExtra(EXTRA_ARTISTS, ArrayList(artists))
            if (artworks != null) i.putStringArrayListExtra(EXTRA_ARTWORKS, ArrayList(artworks.map { it.orEmpty() }))
            if (audios != null) i.putExtra(EXTRA_AUDIOS, audios.toBooleanArray())
            return i
        }

        /** pliki z telefonu */
        fun startFiles(
            context: Context,
            uris: List<String>,
            title: String,
            artist: String?,
            artwork: String?,
            audio: Boolean,
            names: List<String>? = null,
        ) {
            context.startActivity(filesIntent(context, uris, title, artist, artwork, audio, names))
        }

        /** kolejka z biblioteki */
        fun startTracks(context: Context, tracks: List<com.slaytercitytv.slaytube.data.Track>, start: Int, shuffle: Boolean) {
            if (tracks.isEmpty()) return
            context.startActivity(
                filesIntent(
                    context,
                    uris = tracks.map { it.uri },
                    title = tracks[start.coerceIn(0, tracks.size - 1)].title,
                    artist = null,
                    artwork = null,
                    audio = tracks.none { it.isVideo },
                    names = tracks.map { it.title },
                    artists = tracks.map { it.artist },
                    artworks = tracks.map { it.thumbnail },
                    start = start,
                    shuffle = shuffle,
                    audios = tracks.map { !it.isVideo },
                )
            )
        }

        /** strumień online (obraz + opcjonalnie osobny dźwięk) */
        fun startStream(
            context: Context,
            video: String,
            audio: String?,
            userAgent: String?,
            title: String,
            artist: String?,
            artwork: String?,
        ) {
            val i = Intent(context, PlayerActivity::class.java)
                .putStringArrayListExtra(EXTRA_URIS, arrayListOf(video))
                .putExtra(EXTRA_AUDIO_STREAM, audio)
                .putExtra(EXTRA_UA, userAgent)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_ARTIST, artist)
                .putExtra(EXTRA_ARTWORK, artwork)
                .putExtra(EXTRA_AUDIO, false)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        }
    }
}
