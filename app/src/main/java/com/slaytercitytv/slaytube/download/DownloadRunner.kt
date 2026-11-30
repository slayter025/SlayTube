package com.slaytercitytv.slaytube.download

import android.app.NotificationManager
import com.slaytercitytv.slaytube.util.ReportRequest
import com.slaytercitytv.slaytube.util.LastReport
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.SlayTubeApp
import com.slaytercitytv.slaytube.data.DownloadStore
import com.slaytercitytv.slaytube.data.DownloadTask
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.data.SupportPrompt
import com.slaytercitytv.slaytube.data.TaskStatus
import com.slaytercitytv.slaytube.engine.Engine
import com.slaytercitytv.slaytube.engine.YtDlp
import com.slaytercitytv.slaytube.ui.MainActivity
import com.slaytercitytv.slaytube.util.ErrorLogs
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.cleanError
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CancellationException
import java.io.File

/**
 * Właściwe pobieranie jednego zadania: silnik, postęp, zapis do pamięci telefonu, powiadomienie.
 * Używane przez serwis pobierania i przez zadania w tle (zaplanowane pobierania, subskrypcje).
 */
object DownloadRunner {

    private class Tracker {
        var index = 1
        var count = 1
        var lastUpdate = 0L
        var lastStatus: TaskStatus? = null
        val log = ArrayDeque<String>()
    }

    private val itemRegex = Regex("""Downloading (?:item|video) (\d+) of (\d+)""")
    private val speedRegex = Regex("""at\s+~?\s*([\d.]+\s*[KMGT]?i?B/s)""")
    private val sizeRegex = Regex("""of\s+~?\s*([\d.]+\s*[KMGT]?i?B)""")

    private val postTags = linkedMapOf(
        "[Merger]" to R.string.post_merge,
        "[ExtractAudio]" to R.string.post_audio,
        "[EmbedThumbnail]" to R.string.post_cover,
        "[ThumbnailsConvertor]" to R.string.post_thumb_conv,
        "[Metadata]" to R.string.post_meta,
        "[EmbedSubtitle]" to R.string.post_subs,
        "[VideoRemuxer]" to R.string.post_remux,
        "[VideoConvertor]" to R.string.post_vconv,
        "[FixupM3u8]" to R.string.post_fix,
        "[FixupM4a]" to R.string.post_fix_audio,
        "[info] Downloading video thumbnail" to R.string.post_thumb_dl,
        "[info] Writing video thumbnail" to R.string.post_thumb_write,
    )

    /** Uruchamia zadanie; onChange wywoływane przy zmianach postępu (do odświeżania powiadomień). */
    suspend fun run(context: Context, id: String, onChange: () -> Unit = {}) {
        val task = DownloadStore.get(id) ?: return
        if (task.status == TaskStatus.CANCELED) return
        val dir = File(context.cacheDir, "dl/$id")
        val tracker = Tracker()
        try {
            DownloadStore.update(id) {
                it.copy(status = TaskStatus.PREPARING, message = L.s(R.string.msg_starting_download))
            }
            onChange()
            Engine.awaitReady()
            dir.deleteRecursively()
            dir.mkdirs()
            try {
                val request = YtDlp.buildDownload(task, dir, Settings.current)
                YoutubeDL.getInstance().execute(request, id) { progress, eta, line ->
                    onProgress(id, progress, eta, line, tracker, onChange)
                }
            } catch (e: Throwable) {
                if (!YtDlp.isFormatError(e) || DownloadStore.get(id)?.status == TaskStatus.CANCELED) throw e
                DownloadStore.update(id) {
                    it.copy(status = TaskStatus.PREPARING, message = L.s(R.string.msg_retry_client))
                }
                dir.deleteRecursively()
                dir.mkdirs()
                val retry = YtDlp.buildDownload(task, dir, Settings.current, YtDlp.FALLBACK_CLIENTS)
                YoutubeDL.getInstance().execute(retry, id) { progress, eta, line ->
                    onProgress(id, progress, eta, line, tracker, onChange)
                }
            }
            if (DownloadStore.get(id)?.status == TaskStatus.CANCELED) return
            DownloadStore.update(id) {
                it.copy(status = TaskStatus.PROCESSING, message = L.s(R.string.msg_saving), progress = 1f, speed = null)
            }
            onChange()
            val files = dir.walkTopDown().filter { it.isFile }.toList()
            val saved = MediaSaver.saveAll(context, files, task.spec.kind)
            if (saved.isEmpty()) error(L.s(R.string.err_no_file))
            DownloadStore.update(id, persist = true) {
                it.copy(
                    status = TaskStatus.DONE, progress = 1f, outputs = saved, message = null, speed = null,
                    eta = -1, finishedAt = System.currentTimeMillis()
                )
            }
            notifyFinished(context, task, null)
            SupportPrompt.onDownloadCompleted()
        } catch (e: YoutubeDL.CanceledException) {
            markCanceled(id)
        } catch (e: CancellationException) {
            markCanceled(id)
            throw e
        } catch (e: Throwable) {
            if (DownloadStore.get(id)?.status == TaskStatus.CANCELED) return
            val msg = cleanError(e)
            // Pełny log błędu do zgłoszenia (ostatnie linie silnika + surowy komunikat)
            val log = buildString {
                tracker.log.forEach { appendLine(it) }
                appendLine("----")
                appendLine(e.toString())
                (e.message ?: "").lineSequence().take(40).forEach { appendLine(it) }
            }
            ErrorLogs.save(context, id, log)
            // Zapisany od razu: ten raport będzie czekał w Ustawieniach → Zgłoś problem
            LastReport.save(
                context,
                ReportRequest(ReportRequest.Kind.DOWNLOAD, error = msg, url = task.url, format = task.spec.label(), log = log),
            )
            DownloadStore.update(id, persist = true) {
                it.copy(status = TaskStatus.FAILED, message = msg, speed = null, eta = -1)
            }
            notifyFinished(context, task, msg)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun markCanceled(id: String) {
        DownloadStore.update(id, persist = true) { it.copy(status = TaskStatus.CANCELED, speed = null, eta = -1) }
    }

    private fun onProgress(
        id: String, progress: Float, eta: Long, line: String, t: Tracker, onChange: () -> Unit,
    ) {
        if (line.isNotBlank()) {
            t.log.addLast(line.take(400))
            while (t.log.size > 60) t.log.removeFirst()
        }
        itemRegex.find(line)?.let {
            t.index = it.groupValues[1].toIntOrNull() ?: 1
            t.count = it.groupValues[2].toIntOrNull() ?: 1
        }
        val post = postTags.entries.firstOrNull { line.startsWith(it.key) }?.value?.let { L.s(it) }
        val now = System.currentTimeMillis()
        val status = when {
            post != null -> TaskStatus.PROCESSING
            line.startsWith("[download]") && progress >= 0f -> TaskStatus.DOWNLOADING
            else -> t.lastStatus ?: TaskStatus.PREPARING
        }
        val statusChanged = status != t.lastStatus
        if (!statusChanged && now - t.lastUpdate < 300) return
        t.lastUpdate = now
        t.lastStatus = status
        val itemP = (progress.coerceIn(0f, 100f)) / 100f
        val overall = if (t.count > 1) ((t.index - 1) + itemP) / t.count else itemP
        DownloadStore.update(id) {
            if (it.status == TaskStatus.CANCELED) return@update it
            when (status) {
                TaskStatus.DOWNLOADING -> it.copy(
                    status = status,
                    progress = overall,
                    eta = eta,
                    speed = speedRegex.find(line)?.groupValues?.get(1)?.replace(" ", "") ?: it.speed,
                    totalSize = sizeRegex.find(line)?.groupValues?.get(1)?.replace(" ", "") ?: it.totalSize,
                    playlistIndex = if (t.count > 1) "${t.index}/${t.count}" else null,
                    message = null,
                )
                TaskStatus.PROCESSING -> it.copy(
                    status = status,
                    message = post ?: it.message,
                    speed = null,
                    playlistIndex = if (t.count > 1) "${t.index}/${t.count}" else null,
                )
                else -> it.copy(status = status, message = it.message ?: L.s(R.string.msg_analyzing))
            }
        }
        onChange()
    }

    fun openAppIntent(context: Context): PendingIntent {
        val i = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_LIBRARY)
            .putExtra(MainActivity.EXTRA_LIBRARY_DOWNLOADS, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context, 2, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun notifyFinished(context: Context, task: DownloadTask, error: String?) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val n = NotificationCompat.Builder(context, SlayTubeApp.CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setColor(0xFFFF2E63.toInt())
            .setContentTitle(if (error == null) L.s(R.string.notif_done, task.spec.label()) else L.s(R.string.notif_failed))
            .setContentText(if (error == null) task.title else "${task.title}: $error")
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (error == null) task.title else "${task.title}\n$error"))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        runCatching { nm.notify(task.id.hashCode(), n) }
    }
}
