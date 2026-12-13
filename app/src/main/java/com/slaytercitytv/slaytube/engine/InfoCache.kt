package com.slaytercitytv.slaytube.engine

import android.content.Context
import androidx.core.net.toUri
import com.slaytercitytv.slaytube.data.MediaInfo
import com.slaytercitytv.slaytube.util.Links
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** Cache wyników analizy (pamięć + JSON na dysku), żeby ten sam film otwierał się od razu */
object InfoCache {
    private const val VIDEO_TTL = 6 * 60 * 60 * 1000L
    private const val LIST_TTL = 30 * 60 * 1000L
    private const val MAX_MEMORY = 40
    private const val MAX_FILES = 150

    private lateinit var dir: File
    private val memory = object : LinkedHashMap<String, Pair<Long, MediaInfo>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, MediaInfo>>?) =
            size > MAX_MEMORY
    }

    fun init(context: Context) {
        dir = File(context.noBackupFilesDir, "info-cache").apply { mkdirs() }
    }

    private val idRegex = Regex("""^[\w-]{11}$""")

    /** klucz po id filmu, różne linki do tego samego filmu = ten sam wpis */
    fun keyFor(url: String): String {
        if (!Links.isCollection(url)) videoId(url)?.let { return "v_$it" }
        val md = MessageDigest.getInstance("SHA-1").digest(url.trim().toByteArray())
        return "u_" + md.joinToString("") { "%02x".format(it) }
    }

    fun videoId(url: String): String? {
        val u = runCatching { url.toUri() }.getOrNull() ?: return null
        val host = u.host ?: return null
        val path = u.path.orEmpty()
        val id = when {
            host.contains("youtu.be") -> path.trim('/').substringBefore('/')
            path.startsWith("/watch") -> runCatching { u.getQueryParameter("v") }.getOrNull()
            path.startsWith("/shorts/") || path.startsWith("/live/") || path.startsWith("/embed/") ->
                path.split('/').getOrNull(2)
            else -> null
        }
        return id?.takeIf { idRegex.matches(it) }
    }

    private fun ttl(info: MediaInfo) = if (info.isPlaylist) LIST_TTL else VIDEO_TTL

    @Synchronized
    fun get(url: String): MediaInfo? {
        if (!::dir.isInitialized) return null
        val k = keyFor(url)
        val now = System.currentTimeMillis()
        memory[k]?.let { (t, info) ->
            if (now - t < ttl(info)) return info
            memory.remove(k)
        }
        val f = File(dir, "$k.json")
        if (!f.isFile) return null
        return runCatching {
            val o = JSONObject(f.readText())
            val t = o.getLong("t")
            val info = fromJson(o.getJSONObject("i"))
            if (now - t >= ttl(info)) {
                f.delete()
                null
            } else {
                memory[k] = t to info
                info
            }
        }.getOrElse {
            f.delete()
            null
        }
    }

    @Synchronized
    fun put(url: String, info: MediaInfo) {
        if (!::dir.isInitialized) return
        if (info.isLive) return
        val k = keyFor(url)
        val now = System.currentTimeMillis()
        memory[k] = now to info
        runCatching {
            File(dir, "$k.json").writeText(JSONObject().put("t", now).put("i", toJson(info)).toString())
            trim()
        }
    }

    @Synchronized
    fun clear() {
        memory.clear()
        if (::dir.isInitialized) dir.listFiles()?.forEach { it.delete() }
    }

    private fun trim() {
        val files = dir.listFiles() ?: return
        if (files.size <= MAX_FILES) return
        files.sortedBy { it.lastModified() }.take(files.size - MAX_FILES).forEach { it.delete() }
    }

    private fun toJson(i: MediaInfo) = JSONObject().apply {
        put("id", i.id)
        put("url", i.url)
        put("title", i.title)
        putOpt("uploader", i.uploader)
        putOpt("thumbnail", i.thumbnail)
        putOpt("duration", i.duration)
        putOpt("viewCount", i.viewCount)
        put("isPlaylist", i.isPlaylist)
        put("entryCount", i.entryCount)
        put("heights", JSONArray(i.heights))
        put("sizes", JSONObject().apply { i.sizeByHeight.forEach { (h, s) -> put(h.toString(), s) } })
        put("fps", JSONObject().apply { i.fpsByHeight.forEach { (h, f) -> put(h.toString(), f) } })
        putOpt("audioSize", i.audioSize)
        putOpt("maxAudioBitrate", i.maxAudioBitrate)
        put("hasSubtitles", i.hasSubtitles)
        put("isLive", i.isLive)
        putOpt("artist", i.artist)
        putOpt("album", i.album)
        putOpt("channelUrl", i.channelUrl)
        putOpt("channelName", i.channelName)
        put("hasVideo", i.hasVideo)
    }

    private fun JSONObject.s(k: String): String? = if (isNull(k) || !has(k)) null else optString(k)
    private fun JSONObject.l(k: String): Long? = if (isNull(k) || !has(k)) null else optLong(k)

    private fun fromJson(o: JSONObject): MediaInfo {
        val heights = o.getJSONArray("heights").let { a -> List(a.length()) { a.getInt(it) } }
        val sizes = o.getJSONObject("sizes").let { s -> s.keys().asSequence().associate { it.toInt() to s.getLong(it) } }
        val fps = o.getJSONObject("fps").let { s -> s.keys().asSequence().associate { it.toInt() to s.getInt(it) } }
        return MediaInfo(
            id = o.getString("id"),
            url = o.getString("url"),
            title = o.getString("title"),
            uploader = o.s("uploader"),
            thumbnail = o.s("thumbnail"),
            duration = o.l("duration"),
            viewCount = o.l("viewCount"),
            isPlaylist = o.getBoolean("isPlaylist"),
            entryCount = o.getInt("entryCount"),
            heights = heights,
            sizeByHeight = sizes,
            fpsByHeight = fps,
            audioSize = o.l("audioSize"),
            maxAudioBitrate = o.l("maxAudioBitrate")?.toInt(),
            hasSubtitles = o.getBoolean("hasSubtitles"),
            isLive = o.getBoolean("isLive"),
            artist = o.s("artist"),
            album = o.s("album"),
            channelUrl = o.s("channelUrl"),
            channelName = o.s("channelName"),
            hasVideo = o.optBoolean("hasVideo", true),
        )
    }
}
