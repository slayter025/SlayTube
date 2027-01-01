package com.slaytercitytv.slaytube.download

import android.app.NotificationManager
import com.slaytercitytv.slaytube.util.ReportRequest
import com.slaytercitytv.slaytube.util.LastReport
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.SlayTubeApp
import com.slaytercitytv.slaytube.data.DownloadStore
import com.slaytercitytv.slaytube.data.DownloadTask
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.data.SupportPrompt
import com.slaytercitytv.slaytube.data.TaskStatus
import com.slaytercitytv.slaytube.engine.Engine
import com.slaytercitytv.slaytube.engine.PreparedInfo
import com.slaytercitytv.slaytube.engine.YtDlp
import com.slaytercitytv.slaytube.ui.MainActivity
import com.slaytercitytv.slaytube.util.ErrorLogs
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.cleanError
import com.slaytercitytv.slaytube.util.Fmt
import com.slaytercitytv.slaytube.util.Redact
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CancellationException
import java.io.File

/** Pobieranie jednego zadania. Woła to serwis i workery (zaplanowane, subskrypcje). */
object DownloadRunner {
    private const val TAG = "SlayEngine"

    private class Tracker {
        var index = 1
        var count = 1
        var lastUpdate = 0L
        var lastStatus: TaskStatus? = null
        val log = ArrayDeque<String>()
        /** przy fragmencie silnik nie daje procentów */
        var clip = false
        /** sama okładka */
        var thumbOnly = false

        // czasy etapów, liczone od startu danej próby
        val start = SystemClock.elapsedRealtime()
        val attempts = mutableListOf<String>()
        var attemptStart = start
        var firstLine = 0L
        var downloadStart = 0L
        var firstProgress = 0L
        var firstProgressWall = 0L
        var downloadEnd = 0L

        fun newAttempt(name: String) {
            attempts += name
            attemptStart = SystemClock.elapsedRealtime()
            firstLine = 0L
            downloadStart = 0L
            firstProgress = 0L
            firstProgressWall = 0L
            downloadEnd = 0L
        }

        fun summary(createdAt: Long): String {
            val end = SystemClock.elapsedRealtime()
            fun sec(ms: Long) = "%.1fs".format(java.util.Locale.ROOT, ms / 1000.0)
            fun rel(t: Long) = if (t > 0) sec(t - attemptStart) else "-"
            return buildString {
                append("path=").append(attempts.joinToString(">").ifEmpty { "-" })
                append(" | first output ").append(rel(firstLine))
                // tu analiza się skończyła i rusza właściwe pobieranie
                append(" | analysis done ").append(rel(downloadStart))
                append(" | first progress ").append(rel(firstProgress))
                if (firstProgressWall > 0) append(" (from click ").append(sec(firstProgressWall - createdAt)).append(")")
                if (firstProgress > 0) append(" | download ").append(sec((downloadEnd.takeIf { it > 0 } ?: end) - firstProgress))
                if (downloadEnd > 0) append(" | processing ").append(sec(end - downloadEnd))
                append(" | total ").append(sec(end - start))
            }
        }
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

    /** onChange do odświeżania powiadomienia */
    suspend fun run(context: Context, id: String, onChange: () -> Unit = {}) {
        val task = DownloadStore.get(id) ?: return
        if (task.status == TaskStatus.CANCELED) return
        // części z nieudanej próby, silnik je dokończy
        val workName = task.resumeDir ?: id
        val dir = File(context.cacheDir, "dl/$workName")
        var resuming = task.resumeDir != null && dir.isDirectory && (dir.listFiles()?.isNotEmpty() == true)
        var keepWork = false
        val infoFile = File(context.cacheDir, "dl-info/$id.json")
        val tracker = Tracker().apply {
            clip = task.spec.hasClip
            thumbOnly = task.spec.kind == com.slaytercitytv.slaytube.data.DownloadKind.THUMBNAIL
        }
        try {
            DownloadStore.update(id) {
                it.copy(status = TaskStatus.PREPARING, message = L.s(R.string.msg_starting_download))
            }
            onChange()
            Engine.awaitReady()
            if (!resuming) dir.deleteRecursively()
            dir.mkdirs()
            // za mało miejsca: od razu jasny komunikat zamiast błędu w połowie
            val free = Storage.free(context)
            if (free < Storage.MIN_FREE) throw Storage.NoSpace(Storage.MIN_FREE)
            val s = Settings.current
            fun attempt(name: String, build: () -> com.yausername.youtubedl_android.YoutubeDLRequest) {
                tracker.newAttempt(name)
                // przy wznawianiu pierwsza próba korzysta z zachowanych części
                if (resuming) resuming = false else {
                    dir.deleteRecursively()
                    dir.mkdirs()
                }
                YoutubeDL.getInstance().execute(build(), id) { progress, eta, line ->
                    onProgress(id, progress, eta, line, tracker, onChange)
                }
            }
            fun canceled(e: Throwable) =
                e is YoutubeDL.CanceledException || DownloadStore.get(id)?.status == TaskStatus.CANCELED
            // 1. mamy zapisany wynik analizy -> od razu pobieranie, bez pytania YT drugi raz
            val prepared = PreparedInfo.prepare(task, infoFile, s)
            try {
                when {
                    prepared != null -> attempt("prepared") { YtDlp.buildDownload(task, dir, s, prepared = prepared) }
                    // 2. nie mamy -> najpierw lekki klient (bez liczenia JS odtwarzacza)
                    YtDlp.canQuickDownload(task, s) -> try {
                        attempt("quick") { YtDlp.buildDownload(task, dir, s, quickClient = true) }
                    } catch (e: Throwable) {
                        if (canceled(e)) throw e
                        Log.w(TAG, "quick start failed, normal path: ${e.message?.takeLast(200)}")
                        attempt("normal") { YtDlp.buildDownload(task, dir, s) }
                    }
                    else -> attempt("normal") { YtDlp.buildDownload(task, dir, s) }
                }
            } catch (e: Throwable) {
                if (!YtDlp.isFormatError(e) || canceled(e)) throw e
                DownloadStore.update(id) {
                    it.copy(status = TaskStatus.PREPARING, message = L.s(R.string.msg_retry_client))
                }
                attempt("fallback") { YtDlp.buildDownload(task, dir, s, YtDlp.FALLBACK_CLIENTS) }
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
                    eta = -1, finishedAt = System.currentTimeMillis(), resumeDir = null,
                )
            }
            Log.i(TAG, "download ${id.take(8)} done: ${tracker.summary(task.createdAt)}")
            notifyFinished(context, task, null)
            SupportPrompt.onDownloadCompleted()
        } catch (e: YoutubeDL.CanceledException) {
            markCanceled(id)
        } catch (e: CancellationException) {
            markCanceled(id)
            throw e
        } catch (e: Throwable) {
            if (DownloadStore.get(id)?.status == TaskStatus.CANCELED) return
            val parts = Storage.partsSize(dir)
            val freeNow = Storage.free(context)
            // części większe niż 1 MB zostają, żeby ponowienie nie zaczynało od zera
            keepWork = parts > 1024 * 1024 && e !is Storage.NoSpace
            val noSpace = e is Storage.NoSpace || Storage.looksLikeNoSpace(e, freeNow, parts)
            val base = when {
                e is Storage.NoSpace -> L.s(R.string.err_no_space, Fmt.bytes(e.needed) ?: "")
                noSpace -> L.s(R.string.err_no_space, Fmt.bytes(parts + Storage.MIN_FREE) ?: "")
                else -> cleanError(e, task.url)
            }
            val msg = if (keepWork) base + " " + L.s(R.string.err_parts_kept) else base
            // log do zgłoszenia: ostatnie linie silnika + surowy błąd
            val log = buildString {
                tracker.log.forEach { appendLine(it) }
                appendLine("----")
                appendLine(tracker.summary(task.createdAt))
                appendLine("free=${Fmt.bytes(freeNow)} parts=${Fmt.bytes(parts)} resumed=${task.resumeDir != null} kept=$keepWork")
                // pliki robocze: pokazują, na którym etapie (pobieranie, łączenie) coś padło
                dir.listFiles()?.sortedBy { it.name }?.take(12)?.forEach { f ->
                    appendLine("  ${Redact.fileName(f.name)} ${Fmt.bytes(f.length())}")
                }
                appendLine(e.toString())
                (e.message ?: "").lineSequence().take(40).forEach { appendLine(it) }
            }
            ErrorLogs.save(context, id, log)
            // zapisuję od razu, żeby raport czekał w Ustawienia > Zgłoś problem
            LastReport.save(
                context,
                ReportRequest(ReportRequest.Kind.DOWNLOAD, error = msg, url = task.url, format = task.spec.label(), log = log),
            )
            DownloadStore.update(id, persist = true) {
                it.copy(status = TaskStatus.FAILED, message = msg, speed = null, eta = -1, resumeDir = if (keepWork) workName else null)
            }
            notifyFinished(context, task, msg)
        } finally {
            if (!keepWork) dir.deleteRecursively()
            infoFile.delete()
        }
    }

    private fun markCanceled(id: String) {
        DownloadStore.update(id, persist = true) { it.copy(status = TaskStatus.CANCELED, speed = null, eta = -1) }
    }

    private fun onProgress(
        id: String, progress: Float, eta: Long, line: String, t: Tracker, onChange: () -> Unit,
    ) {
        val now0 = SystemClock.elapsedRealtime()
        if (t.firstLine == 0L) t.firstLine = now0
        if (t.downloadStart == 0L && (line.startsWith("[download]") || line.startsWith("[info]") && line.contains("Downloading", true) && line.contains("format", true))) t.downloadStart = now0
        if (t.firstProgress == 0L && line.startsWith("[download]") && progress > 0f) {
            t.firstProgress = now0
            t.firstProgressWall = System.currentTimeMillis()
        }
        // koniec pobierania = pierwszy postprocessor (bez linii o miniaturze, ona bywa wcześniej)
        if (t.downloadEnd == 0L && (t.firstProgress > 0 || t.clip) &&
            postTags.keys.any { !it.startsWith("[info]") && line.startsWith(it) }
        ) t.downloadEnd = now0
        if (line.isNotBlank()) {
            t.log.addLast(line.take(400))
            while (t.log.size > 60) t.log.removeFirst()
        }
        itemRegex.find(line)?.let {
            t.index = it.groupValues[1].toIntOrNull() ?: 1
            t.count = it.groupValues[2].toIntOrNull() ?: 1
        }
        val postTag = postTags.entries.firstOrNull { line.startsWith(it.key) }
        // miniatura do osadzenia leci przed plikiem, to jeszcze nie przetwarzanie
        val preThumb = postTag != null && postTag.key.startsWith("[info]") && !t.thumbOnly && t.downloadEnd == 0L
        val post = postTag?.takeIf { !preThumb }?.value?.let { L.s(it) }
        // fragment idzie bez procentów -> osobny napis i pasek bez wartości
        val clipDownloading = t.clip && post == null && t.downloadEnd == 0L && line.startsWith("[download]") && progress <= 0f
        val now = System.currentTimeMillis()
        val status = when {
            post != null -> TaskStatus.PROCESSING
            clipDownloading -> TaskStatus.PREPARING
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
                else -> it.copy(
                    status = status,
                    message = if (clipDownloading) L.s(R.string.msg_clip_downloading)
                    else it.message ?: L.s(R.string.msg_analyzing),
                )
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
            .setSmallIcon(R.drawable.ic_stat_app)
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
