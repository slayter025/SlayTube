package com.slaytercitytv.slaytube.data

import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.slaytercitytv.slaytube.engine.YtDlp
import com.slaytercitytv.slaytube.transfer.Covers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/** Pliki z folderów SlayTube, których brakuje w bibliotece (np. po ponownej instalacji) */
object LibraryScan {
    private val busy = AtomicBoolean(false)
    private const val PREFS = "slaytube_scan"

    val permissions: List<String> = if (Build.VERSION.SDK_INT >= 33) {
        listOf(android.Manifest.permission.READ_MEDIA_VIDEO, android.Manifest.permission.READ_MEDIA_AUDIO, android.Manifest.permission.READ_MEDIA_IMAGES)
    } else {
        listOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /** bez tej zgody widać tylko pliki zapisane przez obecną instalację */
    fun hasAccess(context: Context) =
        permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    fun cardDismissed(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("dismissed", false)

    fun dismissCard(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putBoolean("dismissed", true) }

    private data class Folder(val uri: android.net.Uri, val path: String, val kind: DownloadKind)

    private val folders = listOf(
        Folder(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), "${Environment.DIRECTORY_MOVIES}/SlayTube/", DownloadKind.VIDEO),
        Folder(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), "${Environment.DIRECTORY_MUSIC}/SlayTube/", DownloadKind.AUDIO),
        Folder(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), "${Environment.DIRECTORY_PICTURES}/SlayTube/", DownloadKind.THUMBNAIL),
    )

    // nazwa z silnika: "[001 - ]Tytuł [identyfikator].rozszerzenie"
    private val engineName = Regex("""^(?:\d{3} - )?(.+?) \[([A-Za-z0-9_-]{6,})]$""")

    /** zwraca liczbę dodanych plików */
    suspend fun scan(context: Context): Int = withContext(Dispatchers.IO) {
        if (!busy.compareAndSet(false, true)) return@withContext 0
        try {
            val outputs = DownloadStore.tasks.value.flatMap { it.outputs }
            val knownUris = outputs.map { it.uri }.toSet()
            val knownNames = outputs.map { it.name to it.size }.toSet()
            val found = mutableListOf<DownloadTask>()
            val cols = arrayOf(
                MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.MIME_TYPE, MediaStore.MediaColumns.DATE_ADDED,
            )
            for (f in folders) {
                runCatching {
                    context.contentResolver.query(
                        f.uri, cols,
                        "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0",
                        arrayOf(f.path + "%"), null,
                    )?.use { c ->
                        while (c.moveToNext()) {
                            val name = c.getString(1) ?: continue
                            val size = c.getLong(2)
                            val uri = ContentUris.withAppendedId(f.uri, c.getLong(0)).toString()
                            if (size <= 0 || uri in knownUris || (name to size) in knownNames) continue
                            val mime = c.getString(3) ?: com.slaytercitytv.slaytube.download.MediaSaver.mimeFor(name.substringAfterLast('.').lowercase())
                            found += build(context, f.kind, SavedFile(uri, name, mime, size), c.getLong(4) * 1000)
                        }
                    }
                }
            }
            DownloadStore.addAll(found)
            found.size
        } finally {
            busy.set(false)
        }
    }

    private fun build(context: Context, kind: DownloadKind, file: SavedFile, added: Long): DownloadTask {
        val id = UUID.randomUUID().toString()
        val base = file.name.substringBeforeLast('.')
        val ext = file.name.substringAfterLast('.', "").lowercase()
        val m = engineName.find(base)
        val ytId = m?.groupValues?.get(2)?.takeIf { it.length == 11 }
        // film z YouTube: okładka z YouTube zamiast wyciągania klatki z pliku
        val meta = Covers.read(context, file, id, frame = ytId == null)
        val cover = meta.cover ?: ytId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
        val spec = when (kind) {
            DownloadKind.VIDEO -> DownloadSpec(kind, height = meta.height?.let { YtDlp.normalizeHeight(it) } ?: 0, container = ext.ifBlank { "mp4" })
            DownloadKind.AUDIO -> DownloadSpec(
                kind, audioFormat = ext.ifBlank { "mp3" },
                audioQuality = meta.bitrate?.let { standardKbps(it) } ?: "320K",
            )
            DownloadKind.THUMBNAIL -> DownloadSpec(kind)
        }
        return DownloadTask(
            id = id,
            url = ytId?.let { "https://www.youtube.com/watch?v=$it" } ?: "",
            title = m?.groupValues?.get(1) ?: meta.title ?: base,
            thumbnail = cover,
            uploader = if (kind == DownloadKind.AUDIO) meta.artist else null,
            duration = meta.duration,
            spec = spec,
            status = TaskStatus.DONE,
            progress = 1f,
            createdAt = added,
            finishedAt = added,
            outputs = listOf(file),
            artist = meta.artist,
            album = meta.album,
        )
    }

    /** bitrate z pliku zaokrąglony do typowych wartości (np. 319 845 b/s -> 320K) */
    private fun standardKbps(bps: Int): String {
        val k = bps / 1000
        val steps = intArrayOf(64, 96, 128, 160, 192, 224, 256, 320)
        return "${steps.minByOrNull { kotlin.math.abs(it - k) } ?: k}K"
    }
}
