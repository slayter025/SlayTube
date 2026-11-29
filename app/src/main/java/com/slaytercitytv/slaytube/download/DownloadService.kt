package com.slaytercitytv.slaytube.download

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.SlayTubeApp
import com.slaytercitytv.slaytube.data.DownloadStore
import com.slaytercitytv.slaytube.data.DownloadTask
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.data.TaskStatus
import com.slaytercitytv.slaytube.util.L
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

/** Serwis pierwszoplanowy: kolejka pobierania, postęp w powiadomieniu. */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val semaphore = Semaphore(Settings.current.concurrent.coerceIn(1, 4))
    private val main = Handler(Looper.getMainLooper())
    private lateinit var nm: NotificationManager
    @Volatile private var lastNotify = 0L
    private var inForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        nm = getSystemService(NotificationManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                goForeground()
                intent.getStringExtra(EXTRA_ID)?.let { launchTask(it) }
            }
            ACTION_CANCEL -> {
                if (inForeground || jobs.isNotEmpty()) goForeground()
                intent.getStringExtra(EXTRA_ID)?.let { cancelTask(it) }
                stopIfIdle()
            }
            else -> stopIfIdle()
        }
        return START_NOT_STICKY
    }

    private fun goForeground() {
        ServiceCompat.startForeground(
            this, FG_ID, summaryNotification(this),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
        inForeground = true
    }

    private fun launchTask(id: String) {
        if (jobs.containsKey(id)) return
        val job = scope.launch {
            semaphore.withPermit { DownloadRunner.run(this@DownloadService, id) { refreshNotification() } }
        }
        jobs[id] = job
        job.invokeOnCompletion {
            jobs.remove(id)
            main.post {
                refreshNotification(force = true)
                stopIfIdle()
            }
        }
    }

    private fun cancelTask(id: String) {
        cancelInStore(id)
        jobs[id]?.cancel()
    }

    private fun stopIfIdle() {
        if (jobs.isEmpty()) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            inForeground = false
            stopSelf()
        }
    }

    private fun refreshNotification(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastNotify < 900) return
        lastNotify = now
        if (jobs.isEmpty() && !force) return
        if (inForeground) runCatching { nm.notify(FG_ID, summaryNotification(this)) }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        jobs.keys.toList().forEach { id ->
            DownloadStore.update(id, persist = true) {
                it.copy(status = TaskStatus.FAILED, message = L.s(R.string.system_timeout))
            }
            runCatching { YoutubeDL.getInstance().destroyProcessById(id) }
        }
        scope.cancel()
        jobs.clear()
        stopIfIdle()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val FG_ID = 4242
        const val ACTION_START = "com.slaytercitytv.slaytube.START"
        const val ACTION_CANCEL = "com.slaytercitytv.slaytube.CANCEL"
        const val EXTRA_ID = "id"

        /**
         * Dodaje zadanie. Przy włączonym "tylko Wi-Fi" i sieci komórkowej zadanie czeka
         * jako zaplanowane, aż pojawi się Wi-Fi. Zwraca true, jeśli pobieranie ruszyło od razu.
         */
        fun enqueue(context: Context, task: DownloadTask, scheduled: Boolean = false): Boolean {
            if (scheduled || DownloadScheduler.mustWaitForWifi(context)) {
                DownloadScheduler.schedule(context, task)
                return false
            }
            DownloadStore.add(task)
            start(context, task.id)
            return true
        }

        fun start(context: Context, id: String) {
            val i = Intent(context, DownloadService::class.java).setAction(ACTION_START).putExtra(EXTRA_ID, id)
            ContextCompat.startForegroundService(context, i)
        }

        fun cancelInStore(id: String) {
            DownloadStore.update(id, persist = true) {
                if (it.status.isActive || it.status == TaskStatus.SCHEDULED)
                    it.copy(status = TaskStatus.CANCELED, message = null, speed = null) else it
            }
            runCatching { YoutubeDL.getInstance().destroyProcessById(id) }
        }

        fun cancel(context: Context, id: String) {
            if (DownloadStore.get(id)?.status == TaskStatus.SCHEDULED) {
                cancelInStore(id)
                return
            }
            val i = Intent(context, DownloadService::class.java).setAction(ACTION_CANCEL).putExtra(EXTRA_ID, id)
            runCatching { context.startService(i) }.onFailure { cancelInStore(id) }
        }

        fun cancelPendingIntent(context: Context, id: String): PendingIntent {
            val i = Intent(context, DownloadService::class.java).setAction(ACTION_CANCEL).putExtra(EXTRA_ID, id)
            return PendingIntent.getService(
                context, id.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        /** Powiadomienie z postępem (wspólne dla serwisu i zadań w tle). */
        fun summaryNotification(context: Context): Notification {
            val active = DownloadStore.tasks.value.filter { it.status.isActive }
            val current = active.firstOrNull { it.status != TaskStatus.QUEUED } ?: active.firstOrNull()
            val b = NotificationCompat.Builder(context, SlayTubeApp.CHANNEL_PROGRESS)
                .setSmallIcon(R.drawable.ic_stat_download)
                .setColor(0xFFFF2E63.toInt())
                .setContentTitle(
                    when {
                        active.size > 1 -> L.s(R.string.notif_tasks, active.size)
                        current != null -> current.title
                        else -> "SlayTube"
                    }
                )
                .setContentText(
                    current?.let { if (active.size > 1) "${it.title} • ${it.statusText()}" else it.statusText() }
                        ?: L.s(R.string.st_preparing)
                )
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setContentIntent(DownloadRunner.openAppIntent(context))
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            if (current != null) {
                if (current.status == TaskStatus.DOWNLOADING && current.progress > 0f) {
                    b.setProgress(1000, (current.progress * 1000).toInt(), false)
                } else {
                    b.setProgress(0, 0, true)
                }
                b.addAction(0, L.s(R.string.cancel), cancelPendingIntent(context, current.id))
            }
            return b.build()
        }
    }
}
