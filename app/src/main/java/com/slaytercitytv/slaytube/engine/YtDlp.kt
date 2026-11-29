package com.slaytercitytv.slaytube.engine

import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.R
import android.content.Context
import com.slaytercitytv.slaytube.data.AppSettings
import com.slaytercitytv.slaytube.data.DownloadKind
import com.slaytercitytv.slaytube.data.DownloadTask
import com.slaytercitytv.slaytube.data.MediaInfo
import com.slaytercitytv.slaytube.data.SearchItem
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.util.Links
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Wszystkie wywołania yt-dlp w jednym miejscu. */
object YtDlp {
    private lateinit var cacheDir: File

    fun init(context: Context) {
        cacheDir = File(context.cacheDir, "yt-dlp-cache").apply { mkdirs() }
    }

    /** Zapasowi klienci YouTube, gdy domyślni nie zwrócą formatów. */
    const val FALLBACK_CLIENTS = "default,tv_simply,web_safari,android_vr,mweb"

    fun isFormatError(e: Throwable): Boolean {
        val m = e.message ?: return false
        return m.contains("Requested format is not available", true) ||
            m.contains("Only images are available", true) ||
            m.contains("No video formats found", true)
    }

    private fun YoutubeDLRequest.common(
        s: AppSettings = Settings.current,
        clientOverride: String? = null,
    ): YoutubeDLRequest {
        addOption("--no-warnings")
        // cache: yt-dlp trzyma tu rozszyfrowane funkcje odtwarzacza YouTube, kolejne zapytania są szybsze
        addOption("--cache-dir", cacheDir.absolutePath)
        addOption("--socket-timeout", 20)
        val client = clientOverride ?: s.playerClient
        if (client.isNotBlank()) {
            addOption("--extractor-args", "youtube:player_client=$client")
        }
        return this
    }

    private fun jsonOut(out: String): JSONObject {
        val start = out.indexOf('{')
        val end = out.lastIndexOf('}')
        require(start >= 0 && end > start) { L.s(R.string.err_no_data) }
        return JSONObject(out.substring(start, end + 1))
    }

    suspend fun search(query: String, count: Int = 25): List<SearchItem> = withContext(Dispatchers.IO) {
        Engine.awaitReady()
        val req = YoutubeDLRequest("ytsearch$count:$query").common().apply {
            addOption("-J")
            addOption("--flat-playlist")
        }
        val o = jsonOut(YoutubeDL.getInstance().execute(req).out)
        val entries = o.optJSONArray("entries") ?: JSONArray()
        buildList {
            for (i in 0 until entries.length()) {
                val e = entries.optJSONObject(i) ?: continue
                val id = e.str("id") ?: continue
                val url = e.str("url")?.takeIf { it.startsWith("http") } ?: "https://www.youtube.com/watch?v=$id"
                add(
                    SearchItem(
                        id = id,
                        url = url,
                        title = e.str("title") ?: L.s(R.string.untitled),
                        channel = e.str("channel") ?: e.str("uploader"),
                        duration = e.num("duration"),
                        viewCount = e.num("view_count"),
                        thumbnail = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                    )
                )
            }
        }
    }

    suspend fun fetchInfo(url: String): MediaInfo = withContext(Dispatchers.IO) {
        Engine.awaitReady()
        try {
            runInfo(url, null, ignoreNoFormats = false)
        } catch (e: Throwable) {
            if (!isFormatError(e)) throw e
            // Domyślni klienci nie dali formatów: próbujemy innych, a w ostateczności
            // pokazujemy chociaż informacje o filmie (np. do pobrania okładki).
            try {
                runInfo(url, FALLBACK_CLIENTS, ignoreNoFormats = false)
            } catch (e2: Throwable) {
                if (!isFormatError(e2)) throw e2
                runInfo(url, FALLBACK_CLIENTS, ignoreNoFormats = true)
            }
        }
    }

    private fun runInfo(url: String, client: String?, ignoreNoFormats: Boolean): MediaInfo {
        val collection = Links.isCollection(url)
        val req = YoutubeDLRequest(url).common(clientOverride = client).apply {
            addOption("-J")
            if (collection) addOption("--flat-playlist") else addOption("--no-playlist")
            if (ignoreNoFormats) addOption("--ignore-no-formats-error")
        }
        return parseInfo(jsonOut(YoutubeDL.getInstance().execute(req).out), url)
    }

    data class StreamInfo(val video: String, val audio: String?, val userAgent: String?)

    data class ChannelFeed(
        val url: String,
        val name: String,
        val avatar: String?,
        val items: List<SearchItem>,
    )

    /** Najnowsze filmy kanału (adres kanału albo dowolnego filmu z tego kanału). */
    suspend fun channelFeed(url: String, limit: Int = 15): ChannelFeed = withContext(Dispatchers.IO) {
        Engine.awaitReady()
        var channelUrl = url
        if (!Links.isChannel(url)) {
            // Link do filmu: najpierw ustalamy kanał
            val req = YoutubeDLRequest(url).common().apply {
                addOption("--no-playlist")
                addOption("--skip-download")
                addOption("--print", "%(channel_url)s")
            }
            channelUrl = YoutubeDL.getInstance().execute(req).out.lines().map { it.trim() }
                .firstOrNull { it.startsWith("http") } ?: error(L.s(R.string.err_no_channel))
        }
        channelUrl = channelUrl.trimEnd('/').removeSuffix("/videos").removeSuffix("/featured")
        val req = YoutubeDLRequest("$channelUrl/videos").common().apply {
            addOption("-J")
            addOption("--flat-playlist")
            addOption("--playlist-end", limit)
        }
        val o = jsonOut(YoutubeDL.getInstance().execute(req).out)
        val entries = o.optJSONArray("entries") ?: JSONArray()
        val name = o.str("channel") ?: o.str("uploader") ?: o.str("title")?.substringBefore(" - ") ?: channelUrl
        var avatar: String? = null
        o.optJSONArray("thumbnails")?.let { arr ->
            var best = -1
            for (i in 0 until arr.length()) {
                val t = arr.optJSONObject(i) ?: continue
                val id = t.str("id") ?: ""
                val w = t.optInt("width", 0)
                val h = t.optInt("height", 0)
                if (id.contains("avatar") || (w > 0 && w == h)) {
                    if (id == "avatar_uncropped") { avatar = t.str("url"); best = Int.MAX_VALUE }
                    else if (w > best) { avatar = t.str("url"); best = w }
                }
            }
        }
        val items = buildList {
            for (i in 0 until entries.length()) {
                val e = entries.optJSONObject(i) ?: continue
                val id = e.str("id") ?: continue
                add(
                    SearchItem(
                        id = id,
                        url = "https://www.youtube.com/watch?v=$id",
                        title = e.str("title") ?: L.s(R.string.untitled),
                        channel = name,
                        duration = e.num("duration"),
                        viewCount = e.num("view_count"),
                        thumbnail = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                    )
                )
            }
        }
        ChannelFeed(channelUrl, name, avatar, items)
    }

    /** Strumień do oglądania online: jeden plik albo osobno obraz i dźwięk. */
    suspend fun streamInfo(url: String): StreamInfo = withContext(Dispatchers.IO) {
        Engine.awaitReady()
        fun run(client: String?): StreamInfo {
            val req = YoutubeDLRequest(url).common(clientOverride = client).apply {
                addOption("--no-playlist")
                addOption(
                    "-f",
                    "b[height<=1080][vcodec!=none][acodec!=none]/bv*[height<=1080]+ba/bv*+ba/b"
                )
                addOption("-S", "vcodec:h264,acodec:aac")
                addOption("-J")
            }
            val o = jsonOut(YoutubeDL.getInstance().execute(req).out)
            val req2 = o.optJSONArray("requested_formats")
            fun ua(f: JSONObject?) = f?.optJSONObject("http_headers")?.str("User-Agent")
            if (req2 != null && req2.length() >= 2) {
                val v = req2.getJSONObject(0)
                val a2 = req2.getJSONObject(1)
                val vu = v.str("url") ?: error(L.s(R.string.err_stream))
                return StreamInfo(vu, a2.str("url"), ua(v) ?: ua(o))
            }
            val u = o.str("url") ?: req2?.optJSONObject(0)?.str("url") ?: error(L.s(R.string.err_stream))
            return StreamInfo(u, null, ua(o))
        }
        try {
            run(null)
        } catch (e: Throwable) {
            if (isFormatError(e)) run(FALLBACK_CLIENTS) else throw e
        }
    }

    private fun parseInfo(o: JSONObject, url: String): MediaInfo {
        val isPlaylist = o.str("_type") == "playlist"
        if (isPlaylist) {
            val entries = o.optJSONArray("entries") ?: JSONArray()
            val first = entries.optJSONObject(0)
            val firstId = first?.str("id")
            return MediaInfo(
                id = o.str("id") ?: "",
                url = url,
                title = o.str("title") ?: L.s(R.string.playlist),
                uploader = o.str("uploader") ?: o.str("channel"),
                thumbnail = bestThumb(o) ?: firstId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" },
                duration = null,
                viewCount = o.num("view_count"),
                isPlaylist = true,
                entryCount = o.optInt("playlist_count", entries.length()).takeIf { it > 0 } ?: entries.length(),
                heights = listOf(2160, 1440, 1080, 720, 480, 360),
                sizeByHeight = emptyMap(),
                fpsByHeight = emptyMap(),
                audioSize = null,
                maxAudioBitrate = null,
                hasSubtitles = false,
                isLive = false,
                album = o.str("title"),
                channelUrl = o.str("channel_url") ?: o.str("uploader_url") ?: url.takeIf { Links.isChannel(it) },
                channelName = o.str("channel") ?: o.str("uploader") ?: o.str("title"),
            )
        }

        val formats = o.optJSONArray("formats") ?: JSONArray()
        val videoSize = HashMap<Int, Long>()
        val fps = HashMap<Int, Int>()
        var audioSize: Long? = null
        var maxAbr = 0
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            val vcodec = f.str("vcodec") ?: "none"
            val acodec = f.str("acodec") ?: "none"
            val size = f.num("filesize") ?: f.num("filesize_approx")
            if (vcodec != "none") {
                val w = f.optInt("width", 0)
                val h = f.optInt("height", 0)
                if (h <= 0) continue
                val p = if (w > 0) min(w, h) else h
                if (p < 144) continue
                val key = normalizeHeight(p)
                if (size != null) videoSize[key] = max(videoSize[key] ?: 0L, size) else videoSize.putIfAbsent(key, 0L)
                val fr = f.optDouble("fps", 0.0).toInt()
                fps[key] = max(fps[key] ?: 0, fr)
            } else if (acodec != "none") {
                val abr = f.optDouble("abr", 0.0).toInt()
                if (abr > maxAbr) maxAbr = abr
                if (size != null) audioSize = max(audioSize ?: 0L, size)
            }
        }
        val heights = videoSize.keys.sortedDescending().ifEmpty { listOf(720, 480, 360) }
        val withAudio = videoSize.mapValues { (_, v) -> if (v > 0) v + (audioSize ?: 0L) else 0L }
            .filterValues { it > 0 }
        val subs = o.optJSONObject("subtitles")

        return MediaInfo(
            id = o.str("id") ?: "",
            url = o.str("webpage_url") ?: url,
            title = o.str("title") ?: L.s(R.string.untitled),
            uploader = o.str("uploader") ?: o.str("channel"),
            thumbnail = o.str("thumbnail") ?: bestThumb(o),
            duration = o.num("duration"),
            viewCount = o.num("view_count"),
            isPlaylist = false,
            entryCount = 1,
            heights = heights,
            sizeByHeight = withAudio,
            fpsByHeight = fps,
            audioSize = audioSize,
            maxAudioBitrate = maxAbr.takeIf { it > 0 },
            hasSubtitles = subs != null && subs.length() > 0,
            isLive = o.optBoolean("is_live", false),
            artist = o.str("artist") ?: o.str("creator"),
            album = o.str("album"),
            channelUrl = o.str("channel_url") ?: o.str("uploader_url"),
            channelName = o.str("channel") ?: o.str("uploader"),
        )
    }

    private fun normalizeHeight(p: Int): Int {
        val ladder = intArrayOf(4320, 2160, 1440, 1080, 720, 480, 360, 240, 144)
        return ladder.firstOrNull { p >= it * 0.92 } ?: p
    }

    private fun bestThumb(o: JSONObject): String? {
        val arr = o.optJSONArray("thumbnails") ?: return null
        var best: String? = null
        var bestW = -1
        for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i) ?: continue
            val u = t.str("url") ?: continue
            val w = t.optInt("width", 0)
            if (w >= bestW) { bestW = w; best = u }
        }
        return best
    }

    /** Buduje polecenie yt-dlp dla zadania pobierania. */
    fun buildDownload(
        task: DownloadTask,
        outDir: File,
        s: AppSettings,
        clientOverride: String? = null,
    ): YoutubeDLRequest {
        val spec = task.spec
        val req = YoutubeDLRequest(task.url).common(s, clientOverride)
        val template = if (spec.playlist) "%(playlist_index)03d - %(title).110B [%(id)s].%(ext)s"
        else "%(title).120B [%(id)s].%(ext)s"
        req.addOption("-o", File(outDir, template).absolutePath)
        req.addOption("--no-mtime")
        req.addOption("--newline")
        req.addOption(if (spec.playlist) "--yes-playlist" else "--no-playlist")
        req.addOption("--concurrent-fragments", s.fragments.coerceIn(1, 16))
        req.addOption("--retries", 10)
        req.addOption("--fragment-retries", 10)
        if (spec.playlist) req.addOption("--ignore-errors")
        if (spec.hasClip && spec.kind != DownloadKind.THUMBNAIL) {
            // Wycinanie fragmentu: pobierany jest tylko wybrany zakres, cięcie dokładne co do klatki
            req.addOption("--download-sections", "*${spec.clipStart}-${spec.clipEnd}")
            req.addOption("--force-keyframes-at-cuts")
        }

        when (spec.kind) {
            DownloadKind.VIDEO -> {
                req.addOption("-f", "bv*+ba/b/bv*+ba*/bv*")
                val sort = buildString {
                    append("res:${spec.height}")
                    if (s.preferH264) append(",vcodec:h264,acodec:aac")
                }
                req.addOption("-S", sort)
                req.addOption("--merge-output-format", spec.container)
                if (s.embedThumbnail) req.addOption("--embed-thumbnail")
                if (s.embedMetadata) req.addOption("--embed-metadata")
                if (s.embedChapters) req.addOption("--embed-chapters")
                if (s.subtitles) {
                    req.addOption("--embed-subs")
                    req.addOption("--sub-langs", s.subLangs.ifBlank { "pl,en" })
                }
            }
            DownloadKind.AUDIO -> {
                req.addOption("-f", "ba/b/ba*")
                req.addOption("-x")
                req.addOption("--audio-format", spec.audioFormat)
                req.addOption("--audio-quality", if (spec.audioFormat == "mp3") spec.audioQuality else "0")
                if (s.embedThumbnail && (spec.audioFormat == "mp3" || spec.audioFormat == "m4a")) {
                    req.addOption("--embed-thumbnail")
                    req.addOption("--convert-thumbnails", "jpg")
                }
                if (s.embedMetadata) req.addOption("--embed-metadata")
            }
            DownloadKind.THUMBNAIL -> {
                req.addOption("--skip-download")
                req.addOption("--ignore-no-formats-error")
                req.addOption("--write-thumbnail")
                req.addOption("--convert-thumbnails", "jpg")
            }
        }
        return req
    }
}

internal fun JSONObject.str(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() && it != "null" }

internal fun JSONObject.num(key: String): Long? {
    if (isNull(key)) return null
    val d = optDouble(key)
    return if (d.isNaN() || d <= 0) null else d.toLong()
}
