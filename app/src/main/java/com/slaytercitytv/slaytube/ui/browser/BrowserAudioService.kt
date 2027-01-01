package com.slaytercitytv.slaytube.ui.browser

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.ui.MainActivity
import com.slaytercitytv.slaytube.util.L
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Trzyma aplikację przy życiu, gdy film z przeglądarki gra w tle jako sam dźwięk */
class BrowserAudioService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, L.s(R.string.channel_browser_audio), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
        )
        ServiceCompat.startForeground(this, ID, build(BrowserMedia.playing.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        // przycisk pauzy w powiadomieniu nadąża za stanem filmu
        scope.launch {
            BrowserMedia.playing.collect { p ->
                getSystemService(NotificationManager::class.java).notify(ID, build(p))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun build(playing: Boolean) = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_stat_app)
        .setColor(0xFFFF2E63.toInt())
        .setContentTitle(BrowserMedia.title.ifBlank { L.s(R.string.browser_audio_title) })
        .setContentText(L.s(R.string.browser_audio_text))
        .setOngoing(true)
        .setSilent(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 7,
                Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_BROWSER)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        )
        .addAction(0, L.s(if (playing) R.string.pip_pause else R.string.pip_play), action(this, ACTION_TOGGLE))
        .addAction(0, L.s(R.string.browser_audio_stop), action(this, ACTION_STOP))
        .build()

    /** przyciski z powiadomienia i z małego okna */
    class Actions : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_TOGGLE -> BrowserMedia.toggle()
                ACTION_STOP -> {
                    BrowserMedia.pause()
                    stop(context)
                }
            }
        }
    }

    companion object {
        private const val CHANNEL = "browser_audio"
        private const val ID = 4711
        const val ACTION_TOGGLE = "com.slaytercitytv.slaytube.BROWSER_TOGGLE"
        const val ACTION_STOP = "com.slaytercitytv.slaytube.BROWSER_STOP"

        fun action(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            context, action.hashCode(),
            Intent(action).setPackage(context.packageName).setClass(context, Actions::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, BrowserAudioService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BrowserAudioService::class.java))
        }
    }
}
