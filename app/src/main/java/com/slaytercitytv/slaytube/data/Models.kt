package com.slaytercitytv.slaytube.data

import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.util.Fmt
import com.slaytercitytv.slaytube.util.L
import org.json.JSONArray
import org.json.JSONObject

/** wynik z ytsearch (--flat-playlist) */
data class SearchItem(
    val id: String,
    val url: String,
    val title: String,
    val channel: String?,
    val duration: Long?,
    val viewCount: Long?,
    val thumbnail: String?,
)

/** to co zwraca `yt-dlp -J` (film albo playlista) */
data class MediaInfo(
    val id: String,
    val url: String,
    val title: String,
    val uploader: String?,
    val thumbnail: String?,
    val duration: Long?,
    val viewCount: Long?,
    val isPlaylist: Boolean,
    val entryCount: Int,
    val heights: List<Int>,
    val sizeByHeight: Map<Int, Long>,
    val fpsByHeight: Map<Int, Int>,
    val audioSize: Long?,
    val maxAudioBitrate: Int?,
    val hasSubtitles: Boolean,
    val isLive: Boolean,
    val artist: String? = null,
    val album: String? = null,
    val channelUrl: String? = null,
    val channelName: String? = null,
    /** false = samo audio (np. SoundCloud), wtedy nie ma sensu pokazywać zakładki Wideo */
    val hasVideo: Boolean = true,
)

enum class DownloadKind { VIDEO, AUDIO, THUMBNAIL }

data class DownloadSpec(
    val kind: DownloadKind,
    val height: Int = 1080,
    val container: String = "mp4",
    val audioFormat: String = "mp3",
    val audioQuality: String = "320K",
    val playlist: Boolean = false,
    val clipStart: Long = -1,
    val clipEnd: Long = -1,
) {
    val hasClip: Boolean get() = clipStart in 0..<clipEnd

    fun label(): String = baseLabel() + if (hasClip) " • ${Fmt.eta(clipStart)}-${Fmt.eta(clipEnd)}" else ""

    private fun baseLabel(): String = when (kind) {
        DownloadKind.VIDEO -> "${Fmt.quality(height)} ${container.uppercase()}"
        DownloadKind.AUDIO -> if (audioFormat == "mp3") {
            "MP3 ${audioQuality.removeSuffix("K")} kbps"
        } else {
            audioFormat.uppercase()
        }
        DownloadKind.THUMBNAIL -> L.s(R.string.spec_cover)
    }

    fun toJson(): JSONObject = JSONObject()
        .put("kind", kind.name)
        .put("height", height)
        .put("container", container)
        .put("audioFormat", audioFormat)
        .put("audioQuality", audioQuality)
        .put("playlist", playlist)
        .put("clipStart", clipStart)
        .put("clipEnd", clipEnd)

    companion object {
        fun fromJson(o: JSONObject) = DownloadSpec(
            kind = runCatching { DownloadKind.valueOf(o.optString("kind")) }.getOrDefault(DownloadKind.VIDEO),
            height = o.optInt("height", 1080),
            container = o.optString("container", "mp4"),
            audioFormat = o.optString("audioFormat", "mp3"),
            audioQuality = o.optString("audioQuality", "320K"),
            playlist = o.optBoolean("playlist", false),
            clipStart = o.optLong("clipStart", -1),
            clipEnd = o.optLong("clipEnd", -1),
        )
    }
}

enum class TaskStatus {
    QUEUED, PREPARING, DOWNLOADING, PROCESSING, DONE, FAILED, CANCELED, SCHEDULED;

    val isActive: Boolean get() = this == QUEUED || this == PREPARING || this == DOWNLOADING || this == PROCESSING
}

data class SavedFile(val uri: String, val name: String, val mime: String, val size: Long) {
    fun toJson(): JSONObject = JSONObject().put("uri", uri).put("name", name).put("mime", mime).put("size", size)

    companion object {
        fun fromJson(o: JSONObject) = SavedFile(
            o.optString("uri"), o.optString("name"), o.optString("mime"), o.optLong("size")
        )
    }
}

data class DownloadTask(
    val id: String,
    val url: String,
    val title: String,
    val thumbnail: String?,
    val uploader: String?,
    val duration: Long?,
    val spec: DownloadSpec,
    val status: TaskStatus = TaskStatus.QUEUED,
    val progress: Float = 0f,
    val speed: String? = null,
    val eta: Long = -1,
    val totalSize: String? = null,
    val message: String? = null,
    val playlistIndex: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val finishedAt: Long = 0,
    val outputs: List<SavedFile> = emptyList(),
    val artist: String? = null,
    val album: String? = null,
    val channelUrl: String? = null,
    /** folder roboczy z częściami po nieudanym pobraniu, ponowienie zaczyna od niego */
    val resumeDir: String? = null,
) {
    val totalBytes: Long get() = outputs.sumOf { it.size }

    fun statusText(): String = when (status) {
        TaskStatus.QUEUED -> L.s(R.string.st_queued)
        TaskStatus.PREPARING -> message ?: L.s(R.string.st_preparing)
        TaskStatus.DOWNLOADING -> buildString {
            playlistIndex?.let { append("[$it] ") }
            append("${(progress * 100).toInt()}%")
            speed?.let { append(" • $it") }
            if (eta > 0) append(" • " + L.s(R.string.st_left, Fmt.eta(eta)))
        }
        TaskStatus.PROCESSING -> message ?: L.s(R.string.st_processing)
        TaskStatus.DONE -> L.s(R.string.st_done)
        TaskStatus.FAILED -> message ?: L.s(R.string.st_error)
        TaskStatus.CANCELED -> L.s(R.string.st_canceled)
        TaskStatus.SCHEDULED -> message ?: L.s(R.string.st_scheduled)
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("url", url)
        .put("title", title)
        .put("thumbnail", thumbnail ?: "")
        .put("uploader", uploader ?: "")
        .put("duration", duration ?: -1)
        .put("spec", spec.toJson())
        .put("status", status.name)
        .put("message", message ?: "")
        .put("createdAt", createdAt)
        .put("finishedAt", finishedAt)
        .put("outputs", JSONArray().apply { outputs.forEach { put(it.toJson()) } })
        .put("artist", artist ?: "")
        .put("album", album ?: "")
        .put("channelUrl", channelUrl ?: "")
        .put("resumeDir", resumeDir ?: "")

    companion object {
        fun fromJson(o: JSONObject): DownloadTask {
            val outs = o.optJSONArray("outputs")
            return DownloadTask(
                id = o.optString("id"),
                url = o.optString("url"),
                title = o.optString("title"),
                thumbnail = o.optString("thumbnail").ifBlank { null },
                uploader = o.optString("uploader").ifBlank { null },
                duration = o.optLong("duration", -1).takeIf { it > 0 },
                spec = DownloadSpec.fromJson(o.optJSONObject("spec") ?: JSONObject()),
                status = runCatching { TaskStatus.valueOf(o.optString("status")) }.getOrDefault(TaskStatus.FAILED),
                message = o.optString("message").ifBlank { null },
                createdAt = o.optLong("createdAt"),
                finishedAt = o.optLong("finishedAt"),
                outputs = buildList {
                    if (outs != null) for (i in 0 until outs.length()) {
                        outs.optJSONObject(i)?.let { add(SavedFile.fromJson(it)) }
                    }
                },
                artist = o.optString("artist").ifBlank { null },
                album = o.optString("album").ifBlank { null },
                channelUrl = o.optString("channelUrl").ifBlank { null },
                resumeDir = o.optString("resumeDir").ifBlank { null },
            )
        }
    }
}

/** długość pliku, przy fragmencie tylko fragmentu */
val DownloadTask.effectiveDuration: Long?
    get() = if (spec.hasClip) spec.clipEnd - spec.clipStart else duration
