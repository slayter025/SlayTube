package com.slaytercitytv.slaytube.transfer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.net.toUri
import com.slaytercitytv.slaytube.data.SavedFile
import java.io.File

/** Okładki i opis plików spoza silnika (z komputera, z drugiego telefonu, z folderów) */
object Covers {
    data class Meta(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        /** w sekundach */
        val duration: Long? = null,
        val cover: String? = null,
        /** bitrate w bitach na sekundę i krótszy bok obrazu filmu */
        val bitrate: Int? = null,
        val height: Int? = null,
    )

    private const val MAX = 720

    fun dir(context: Context) = File(context.filesDir, "covers").apply { mkdirs() }

    fun fileFor(context: Context, id: String) = File(dir(context), "$id.jpg")

    /** ścieżka pliku okładki, jeśli miniatura zadania to nasz plik */
    fun localFile(context: Context, thumbnail: String?): File? {
        val path = thumbnail?.takeIf { it.startsWith("file:") }?.toUri()?.path ?: return null
        val f = File(path)
        return f.takeIf { it.parentFile == dir(context) && it.isFile }
    }

    /** okładka z bajtów, zmniejszona */
    fun save(context: Context, id: String, bytes: ByteArray): String? = runCatching {
        val bmp = decode(bytes) ?: return null
        write(context, id, bmp)
    }.getOrNull()

    /** dane i okładka z samego pliku; obraz jest swoją okładką */
    fun read(context: Context, file: SavedFile, id: String, frame: Boolean = true): Meta {
        if (file.mime.startsWith("image")) return Meta(cover = file.uri)
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, file.uri.toUri())
            fun key(k: Int) = r.extractMetadata(k)?.trim()?.takeIf { it.isNotEmpty() }
            val pic = r.embeddedPicture?.let { decode(it) }
                ?: if (frame && file.mime.startsWith("video")) frame(r) else null
            val vw = key(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val vh = key(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            Meta(
                title = key(MediaMetadataRetriever.METADATA_KEY_TITLE),
                artist = key(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: key(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                album = key(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                duration = key(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { it / 1000 }?.takeIf { it > 0 },
                cover = pic?.let { write(context, id, it) },
                bitrate = key(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull(),
                height = if (vw != null && vh != null) minOf(vw, vh) else vh,
            )
        } catch (e: Exception) {
            Meta()
        } finally {
            runCatching { r.release() }
        }
    }

    /** klatka z 10% długości filmu, żeby nie trafić w czarny początek */
    private fun frame(r: MediaMetadataRetriever): Bitmap? = runCatching {
        val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        val at = (ms * 100).coerceAtMost(30_000_000L) // mikrosekundy
        r.getScaledFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, MAX, MAX)
    }.getOrNull()

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX && bounds.outHeight / (sample * 2) >= MAX) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun write(context: Context, id: String, bmp: Bitmap): String {
        val scale = MAX.toFloat() / maxOf(bmp.width, bmp.height)
        val out = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        val f = fileFor(context, id)
        f.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        return Uri.fromFile(f).toString()
    }

    /** usuwa okładki zadań, których już nie ma */
    fun cleanup(context: Context, keep: Collection<String?>) {
        val used = keep.mapNotNull { localFile(context, it)?.name }.toSet()
        dir(context).listFiles()?.filter { it.name !in used }?.forEach { it.delete() }
    }
}
