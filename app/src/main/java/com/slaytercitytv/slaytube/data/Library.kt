package com.slaytercitytv.slaytube.data

import android.content.Context
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.util.L
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Jeden plik audio albo wideo z pobranego zadania */
data class Track(
    val id: String,
    val taskId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val uri: String,
    val mime: String,
    val thumbnail: String?,
    val duration: Long?,
    val size: Long,
    val addedAt: Long,
    val clipped: Boolean = false,
    val isVideo: Boolean = false,
)

data class Artist(val name: String, val tracks: List<Track>)
data class Album(val name: String, val artist: String, val thumbnail: String?, val tracks: List<Track>)

object Library {
    private val idSuffix = Regex("""\s*\[[\w-]{6,}]$""")
    private val indexPrefix = Regex("""^\d{1,4}\s*-\s*""")

    fun cleanName(fileName: String): String =
        fileName.substringBeforeLast('.').replace(idSuffix, "").replace(indexPrefix, "").trim()

    /** utwory audio z pobranych, najnowsze na górze */
    fun tracks(tasks: List<DownloadTask>): List<Track> = tasks
        .filter { it.status == TaskStatus.DONE && it.spec.kind == DownloadKind.AUDIO }
        .flatMap { t ->
            t.outputs.mapIndexed { i, f ->
                val multi = t.outputs.size > 1
                Track(
                    id = "${t.id}#$i",
                    taskId = t.id,
                    title = if (multi) cleanName(f.name) else t.title,
                    artist = t.artist ?: t.uploader ?: L.s(R.string.unknown_artist),
                    album = t.album ?: if (multi) t.title else null,
                    uri = f.uri,
                    mime = f.mime,
                    thumbnail = t.thumbnail,
                    duration = if (multi) null else t.effectiveDuration,
                    size = f.size,
                    addedAt = t.finishedAt.takeIf { it > 0 } ?: t.createdAt,
                    clipped = t.spec.hasClip,
                )
            }
        }
        .sortedByDescending { it.addedAt }

    private val videoExt = setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp", "ts", "flv")

    /** filmy z pobranych (bez napisów, miniatur i innych plików obok), najnowsze na górze */
    fun videos(tasks: List<DownloadTask>): List<Track> = tasks
        .filter { it.status == TaskStatus.DONE && it.spec.kind == DownloadKind.VIDEO }
        .flatMap { t ->
            val files = t.outputs.filter { f ->
                f.mime.startsWith("video/") || f.name.substringAfterLast('.', "").lowercase() in videoExt
            }
            files.mapIndexed { i, f ->
                val multi = files.size > 1
                Track(
                    id = "${t.id}#v${t.outputs.indexOf(f)}",
                    taskId = t.id,
                    title = if (multi) cleanName(f.name) else t.title,
                    artist = t.uploader ?: t.artist ?: L.s(R.string.unknown_artist),
                    album = if (multi) t.title else null,
                    uri = f.uri,
                    mime = f.mime.ifBlank { "video/*" },
                    thumbnail = t.thumbnail,
                    duration = if (multi) null else t.effectiveDuration,
                    size = f.size,
                    addedAt = t.finishedAt.takeIf { it > 0 } ?: t.createdAt,
                    clipped = t.spec.hasClip,
                    isVideo = true,
                )
            }
        }
        .sortedByDescending { it.addedAt }

    fun artists(tracks: List<Track>): List<Artist> = tracks
        .groupBy { it.artist }
        .map { (name, list) -> Artist(name, list) }
        .sortedBy { it.name.lowercase() }

    fun albums(tracks: List<Track>): List<Album> = tracks
        .groupBy { it.album ?: L.s(R.string.singles) }
        .map { (name, list) -> Album(name, list.first().artist, list.firstOrNull { it.thumbnail != null }?.thumbnail, list) }
        .sortedBy { it.name.lowercase() }
}

data class Playlist(val id: String, val name: String, val trackIds: List<String>, val createdAt: Long)

/** Playlisty usera, trzymane w JSON */
object PlaylistStore {
    private lateinit var file: File
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    fun init(context: Context) {
        file = File(context.filesDir, "playlists.json")
        _playlists.value = runCatching {
            if (!file.exists()) return@runCatching emptyList()
            val arr = JSONArray(file.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val ids = o.optJSONArray("tracks") ?: JSONArray()
                Playlist(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    trackIds = List(ids.length()) { ids.getString(it) },
                    createdAt = o.optLong("createdAt"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun create(name: String): Playlist {
        val p = Playlist(UUID.randomUUID().toString(), name.trim(), emptyList(), System.currentTimeMillis())
        _playlists.update { it + p }
        save()
        return p
    }

    fun rename(id: String, name: String) = edit(id) { it.copy(name = name.trim()) }
    fun delete(id: String) {
        _playlists.update { list -> list.filterNot { it.id == id } }
        save()
    }

    fun add(id: String, trackIds: List<String>) = edit(id) { p -> p.copy(trackIds = p.trackIds + trackIds.filterNot { it in p.trackIds }) }
    fun remove(id: String, trackId: String) = edit(id) { p -> p.copy(trackIds = p.trackIds - trackId) }

    private fun edit(id: String, block: (Playlist) -> Playlist) {
        _playlists.update { list -> list.map { if (it.id == id) block(it) else it } }
        save()
    }

    private fun save() {
        val snapshot = _playlists.value
        io.launch {
            runCatching {
                val arr = JSONArray()
                snapshot.forEach { p ->
                    arr.put(
                        JSONObject().put("id", p.id).put("name", p.name).put("createdAt", p.createdAt)
                            .put("tracks", JSONArray(p.trackIds))
                    )
                }
                file.writeText(arr.toString())
            }
        }
    }
}
