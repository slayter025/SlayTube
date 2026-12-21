package com.slaytercitytv.slaytube.download

import android.content.ContentValues
import androidx.core.net.toUri
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.DownloadKind
import com.slaytercitytv.slaytube.data.SavedFile
import com.slaytercitytv.slaytube.util.L
import java.io.File
import java.io.IOException

/** przenosi gotowe pliki z cache do Filmy/Muzyka/Obrazy > SlayTube */
object MediaSaver {
    private val videoExt = setOf("mp4", "mkv", "webm", "mov", "3gp")
    private val audioExt = setOf("mp3", "m4a", "opus", "ogg", "flac", "wav", "aac")
    private val imageExt = setOf("jpg", "jpeg", "png", "webp")

    private val fallbackMime = mapOf(
        "mp4" to "video/mp4", "mkv" to "video/x-matroska", "webm" to "video/webm", "mov" to "video/quicktime",
        "3gp" to "video/3gpp", "mp3" to "audio/mpeg", "m4a" to "audio/mp4", "opus" to "audio/ogg",
        "ogg" to "audio/ogg", "flac" to "audio/flac", "wav" to "audio/x-wav", "aac" to "audio/aac",
        "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png", "webp" to "image/webp",
    )

    fun saveAll(context: Context, files: List<File>, kind: DownloadKind): List<SavedFile> {
        val allowed = when (kind) {
            DownloadKind.VIDEO -> videoExt
            DownloadKind.AUDIO -> audioExt
            DownloadKind.THUMBNAIL -> imageExt
        }
        return files
            .filter { it.isFile && it.length() > 0 && it.extension.lowercase() in allowed }
            .sortedBy { it.name }
            .map { save(context, it) }
    }

    /** czy plik o takiej nazwie da się dodać do biblioteki (film, muzyka, obraz) */
    fun kindOf(name: String): DownloadKind? = when (name.substringAfterLast('.', "").lowercase()) {
        in videoExt -> DownloadKind.VIDEO
        in audioExt -> DownloadKind.AUDIO
        in imageExt -> DownloadKind.THUMBNAIL
        else -> null
    }

    fun mimeFor(ext: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: fallbackMime[ext] ?: "application/octet-stream"

    fun save(context: Context, file: File): SavedFile {
        val ext = file.extension.lowercase()
        val mime = mimeFor(ext)
        val (collection, relPath) = when {
            mime.startsWith("video") ->
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${Environment.DIRECTORY_MOVIES}/SlayTube"
            mime.startsWith("audio") ->
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${Environment.DIRECTORY_MUSIC}/SlayTube"
            mime.startsWith("image") ->
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${Environment.DIRECTORY_PICTURES}/SlayTube"
            else ->
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${Environment.DIRECTORY_DOWNLOADS}/SlayTube"
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri: Uri = resolver.insert(collection, values)
            ?: throw IOException(L.s(R.string.err_mediastore))
        try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out, 256 * 1024) }
            } ?: throw IOException(L.s(R.string.err_write))
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        return SavedFile(uri.toString(), file.name, mime, file.length())
    }

    fun delete(context: Context, files: List<SavedFile>): Boolean {
        var ok = true
        files.forEach { f ->
            val res = runCatching { context.contentResolver.delete(f.uri.toUri(), null, null) }.getOrDefault(0)
            if (res <= 0) ok = false
        }
        return ok
    }
}
