package com.slaytercitytv.slaytube

import kotlinx.coroutines.launch
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.slaytercitytv.slaytube.data.DownloadStore
import com.slaytercitytv.slaytube.data.PlaylistStore
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.data.SubscriptionStore
import com.slaytercitytv.slaytube.data.SupportPrompt
import com.slaytercitytv.slaytube.download.DownloadScheduler
import com.slaytercitytv.slaytube.engine.Engine
import com.slaytercitytv.slaytube.engine.YtDlp
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.widget.WidgetUpdater

class SlayTubeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        com.slaytercitytv.slaytube.util.CrashReporter.install(this)
        Settings.init(this)
        com.slaytercitytv.slaytube.data.Network.init(this)
        com.slaytercitytv.slaytube.data.CdaPremium.init(this)
        L.init(this)
        SupportPrompt.init(this)
        DownloadStore.init(this)
        // brakujące pliki z folderów SlayTube, po sprzątaniu okładek
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            kotlinx.coroutines.delay(5000)
            runCatching { com.slaytercitytv.slaytube.data.LibraryScan.scan(this@SlayTubeApp) }
        }
        PlaylistStore.init(this)
        SubscriptionStore.init(this)
        YtDlp.init(this)
        WidgetUpdater.init(this)
        DownloadStore.listener = { important -> WidgetUpdater.onDownloadsChanged(important) }
        SubscriptionStore.listener = { WidgetUpdater.onFeedChanged() }
        createChannels()
        Engine.start(this)
        SubscriptionStore.schedule(this)
        DownloadScheduler.enqueueWork(this)
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PROGRESS, L.s(R.string.channel_progress), NotificationManager.IMPORTANCE_LOW).apply {
                description = L.s(R.string.channel_progress_desc)
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, L.s(R.string.channel_done), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = L.s(R.string.channel_done_desc)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SUBS, L.s(R.string.channel_subs), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = L.s(R.string.channel_subs_desc)
            }
        )
    }

    companion object {
        const val CHANNEL_PROGRESS = "downloads_progress"
        const val CHANNEL_DONE = "downloads_done"
        const val CHANNEL_SUBS = "subscriptions"
    }
}
