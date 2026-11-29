package com.slaytercitytv.slaytube.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.slaytercitytv.slaytube.widget.PlayerWidgetState
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.ui.player.PlayerActivity
import com.slaytercitytv.slaytube.util.LocaleHelper

/**
 * Serwis odtwarzania: trzyma odtwarzacz poza ekranem, więc film i muzyka grają dalej po wyjściu
 * z aplikacji. Daje powiadomienie z przyciskami, sterowanie na ekranie blokady i ze słuchawek.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var ticker: Runnable? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(MergingSourceFactory(this))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        val open = PendingIntent.getActivity(
            this, 7,
            Intent(this, PlayerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        Companion.player = player
        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) SleepTimer.onPausedAtEndOfItem()
            }

            override fun onEvents(p: Player, events: Player.Events) {
                PlayerWidgetState.onPlayerChanged(this@PlaybackService, p)
            }
        })
        // Odświeżanie paska postępu w widżecie podczas grania
        ticker = object : Runnable {
            override fun run() {
                if (player.isPlaying) PlayerWidgetState.onPlayerChanged(this@PlaybackService, player, force = true)
                handler.postDelayed(this, 10_000)
            }
        }
        handler.postDelayed(ticker!!, 10_000)

        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setCallback(object : MediaSession.Callback {
                // Kontroler przekazuje adres w RequestMetadata, tu zamieniamy go na grywalny element
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> {
                    val resolved = mediaItems.map { item ->
                        val uri = item.requestMetadata.mediaUri
                        if (uri != null) item.buildUpon().setUri(uri).build() else item
                    }.toMutableList()
                    return Futures.immediateFuture(resolved)
                }
            })
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0 || !Settings.current.backgroundPlay) {
            p?.stop()
            stopSelf()
        }
    }

    override fun onDestroy() {
        ticker?.let { handler.removeCallbacks(it) }
        SleepTimer.cancel()
        Companion.player = null
        PlayerWidgetState.onPlayerReleased(this)
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    companion object {
        /** Odtwarzacz dostępny w obrębie aplikacji (wyłącznik czasowy, widżet). */
        @Volatile var player: ExoPlayer? = null

        const val EXTRA_AUDIO_URI = "audio_uri"
        const val EXTRA_USER_AGENT = "ua"
        const val EXTRA_IS_AUDIO = "is_audio"
    }
}

/**
 * Fabryka źródeł: strumień online z YouTube bywa podzielony na osobny obraz i dźwięk.
 * Wtedy oba są odtwarzane razem jako jedno źródło.
 */
@OptIn(UnstableApi::class)
class MergingSourceFactory(private val context: Context) : MediaSource.Factory {
    private val default = DefaultMediaSourceFactory(context)
    private var drm: DrmSessionManagerProvider? = null
    private var errors: LoadErrorHandlingPolicy? = null

    override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider): MediaSource.Factory {
        drm = drmSessionManagerProvider
        default.setDrmSessionManagerProvider(drmSessionManagerProvider)
        return this
    }

    override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory {
        errors = loadErrorHandlingPolicy
        default.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        return this
    }

    override fun getSupportedTypes(): IntArray = default.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val extras = mediaItem.requestMetadata.extras
        val ua = extras?.getString(PlaybackService.EXTRA_USER_AGENT)
        val audio = extras?.getString(PlaybackService.EXTRA_AUDIO_URI)
        val factory = if (ua.isNullOrBlank()) default else {
            val http = DefaultHttpDataSource.Factory().setUserAgent(ua).setAllowCrossProtocolRedirects(true)
            DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)).also { f ->
                drm?.let { f.setDrmSessionManagerProvider(it) }
                errors?.let { f.setLoadErrorHandlingPolicy(it) }
            }
        }
        val main = factory.createMediaSource(mediaItem)
        return if (audio.isNullOrBlank()) main
        else MergingMediaSource(main, factory.createMediaSource(MediaItem.fromUri(audio)))
    }
}
