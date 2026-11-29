package com.slaytercitytv.slaytube.download

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.DownloadStore
import com.slaytercitytv.slaytube.data.DownloadTask
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.data.TaskStatus
import com.slaytercitytv.slaytube.util.L
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Pobieranie zaplanowane: zadania czekają (status SCHEDULED), aż spełnione będą warunki
 * z ustawień: Wi-Fi, ładowanie, pora nocna. Uruchamia je WorkManager.
 */
object DownloadScheduler {
    private const val WORK_NAME = "scheduled_downloads"
    const val NIGHT_START = 1
    const val NIGHT_END = 7

    fun isOnUnmetered(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    fun mustWaitForWifi(context: Context): Boolean = Settings.current.wifiOnly && !isOnUnmetered(context)

    fun schedule(context: Context, task: DownloadTask) {
        val s = Settings.current
        val reason = buildList {
            if (s.wifiOnly) add(L.s(R.string.wait_wifi))
            if (s.scheduleCharging) add(L.s(R.string.wait_charging))
            if (s.scheduleNight) add(L.s(R.string.wait_night))
        }.joinToString(", ")
        DownloadStore.add(
            task.copy(
                status = TaskStatus.SCHEDULED,
                message = if (reason.isBlank()) L.s(R.string.st_scheduled) else L.s(R.string.st_waiting_for, reason),
            )
        )
        enqueueWork(context)
    }

    fun isNight(now: Calendar = Calendar.getInstance()): Boolean {
        val h = now.get(Calendar.HOUR_OF_DAY)
        return h in NIGHT_START until NIGHT_END
    }

    private fun delayToNightMs(): Long {
        val now = Calendar.getInstance()
        if (isNight(now)) return 0
        val start = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, NIGHT_START); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        return start.timeInMillis - now.timeInMillis
    }

    /** Ustawia (lub odświeża) zadanie w tle z aktualnymi warunkami. */
    fun enqueueWork(context: Context) {
        if (DownloadStore.tasks.value.none { it.status == TaskStatus.SCHEDULED }) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            return
        }
        val s = Settings.current
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (s.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresCharging(s.scheduleCharging)
            .build()
        val delay = if (s.scheduleNight) delayToNightMs() else 0L
        val req = OneTimeWorkRequestBuilder<ScheduledDownloadWorker>()
            .setConstraints(constraints)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, req)
    }

    /** "Pobierz teraz" dla zaplanowanego zadania. */
    fun startNow(context: Context, id: String) {
        DownloadStore.update(id, persist = true) { it.copy(status = TaskStatus.QUEUED, message = null) }
        DownloadService.start(context, id)
        enqueueWork(context)
    }
}

class ScheduledDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val s = Settings.current
        if (s.scheduleNight && !DownloadScheduler.isNight()) {
            DownloadScheduler.enqueueWork(applicationContext)
            return Result.success()
        }
        // Długie pobieranie: próbujemy działać jako usługa pierwszoplanowa (wymaga zgody na pracę w tle)
        runCatching { setForeground(foregroundInfo()) }
        val ids = DownloadStore.tasks.value.filter { it.status == TaskStatus.SCHEDULED }.map { it.id }
        for (id in ids) {
            if (isStopped) break
            if (s.scheduleNight && !DownloadScheduler.isNight()) break
            DownloadStore.update(id, persist = true) { it.copy(status = TaskStatus.QUEUED, message = null) }
            DownloadRunner.run(applicationContext, id) {
                runCatching { setForegroundAsync(foregroundInfo()) }
            }
        }
        // Zadania, które nie zdążyły (zatrzymanie, koniec nocy), wracają do kolejki zaplanowanych
        DownloadStore.tasks.value.filter { it.status == TaskStatus.QUEUED && it.id in ids }.forEach { t ->
            DownloadStore.update(t.id, persist = true) { it.copy(status = TaskStatus.SCHEDULED) }
        }
        DownloadScheduler.enqueueWork(applicationContext)
        return Result.success()
    }

    private fun foregroundInfo(): ForegroundInfo =
        ForegroundInfo(
            DownloadService.FG_ID + 1,
            DownloadService.summaryNotification(applicationContext),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo()
}
