package com.slaytercitytv.slaytube.engine

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.AppSettings
import com.slaytercitytv.slaytube.data.DownloadKind
import com.slaytercitytv.slaytube.data.DownloadTask
import com.slaytercitytv.slaytube.data.MediaInfo
import com.slaytercitytv.slaytube.data.CdaPremium
import com.slaytercitytv.slaytube.data.Network
import com.slaytercitytv.slaytube.data.SearchItem
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.sites.Sites
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.Links
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Wszystkie wywołania yt-dlp w jednym miejscu */
object YtDlp {
    private lateinit var cacheDir: File

    fun init(context: Context) {
        // noBackupFilesDir, bo cacheDir system potrafi wyczyścić,
        // a tu yt-dlp trzyma dane odtwarzacza YT
        cacheDir = File(context.noBackupFilesDir, "yt-dlp-cache").apply { mkdirs() }
        EngineHost.init(context)
        InfoCache.init(context)
        PreparedInfo.init(context)
    }

    private const val TAG = "SlayEngine"

    /** do szybkiego podglądu, bez JS odtwarzacza */
    private const val QUICK_CLIENT = "visionos"

    /** najpierw stały proces, jak zajęty / niedostępny to zwykle przez bibliotekę */
    private suspend fun exec(req: YoutubeDLRequest, label: String, useWorker: Boolean = true): String {
        val t0 = SystemClock.elapsedRealtime()
        if (useWorker) {
            val args = EngineHost.libraryArgs() + req.buildCommand()
            val r = try {
                EngineHost.tryExecute(args)
            } catch (e: YoutubeDLException) {
                Log.w(TAG, "$label failed after ${SystemClock.elapsedRealtime() - t0} ms: ${e.message?.takeLast(300)}")
                throw e
            }
            r?.let {
                Log.i(TAG, "$label: ${SystemClock.elapsedRealtime() - t0} ms (worker, engine ${it.ms} ms)")
                return it.out
            }
        }
        val out = withContext(Dispatchers.IO) { YoutubeDL.getInstance().execute(req).out }
        Log.i(TAG, "$label: ${SystemClock.elapsedRealtime() - t0} ms (process)")
        return out
    }

    /** zapasowi klienci, jak domyślni nie dadzą formatów */
    const val FALLBACK_CLIENTS = "default,tv_simply,web_safari,android_vr,mweb"

    fun isFormatError(e: Throwable): Boolean {
        val m = e.message ?: return false
        return m.contains("Requested format is not available", true) ||
            m.contains("Only images are available", true) ||
            m.contains("No video formats found", true)
    }

    private fun YoutubeDLRequest.common(
        target: String?,
        s: AppSettings = Settings.current,
        clientOverride: String? = null,
        quick: Boolean = false,
        light: Boolean = false,
    ): YoutubeDLRequest {
        addOption("--no-warnings")
        // cache yt-dlp (rozszyfrowane funkcje odtwarzacza), kolejne zapytania szybsze
        addOption("--cache-dir", cacheDir.absolutePath)
        addOption("--socket-timeout", 20)
        val args = mutableListOf<String>()
        val client = if (quick) QUICK_CLIENT else clientOverride ?: s.playerClient
        if (client.isNotBlank()) args += "player_client=$client"
        // lekka analiza: bez HLS/DASH i auto tłumaczeń napisów, mniej zapytań i mniejszy JSON
        if (quick || light) args += "skip=hls,dash,translated_subs"
        if (args.isNotEmpty()) addOption("--extractor-args", "youtube:" + args.joinToString(";"))
        // sieć i dostęp: proxy, kraj, logowanie (tylko dla stron, których dotyczą)
        Network.proxyFor(target)?.let { addOption("--proxy", it) }
        Network.current.country.takeIf { it.isNotBlank() }?.let { addOption("--xff", it) }
        Network.cookiesFor(target)?.let { addOption("--cookies", it.absolutePath) }
        // CDA Premium: z loginem silnik idzie przez API CDA, token czeka w jego cache
        if (CdaPremium.handles(target)) CdaPremium.engineCredentials()?.let { (user, pass) ->
            addOption("--username", user)
            addOption("--password", pass)
        }
        return this
    }

    private fun jsonText(out: String): String {
        val start = out.indexOf('{')
        val end = out.lastIndexOf('}')
        require(start in 0..<end) { L.s(R.string.err_no_data) }
        return out.substring(start, end + 1)
    }

    private fun jsonOut(out: String): JSONObject = JSONObject(jsonText(out))

    suspend fun search(query: String, source: String = "youtube", count: Int = 25): List<SearchItem> = withContext(Dispatchers.IO) {
        Engine.awaitReady()
        if (source == "soundcloud" || source == "cda") {
            val site = if (source == "cda") "https://www.cda.pl/" else "https://soundcloud.com/"
            // te same proxy / ciasteczka / cache co przy pobieraniu
            val args = EngineHost.libraryArgs() + YoutubeDLRequest(site).common(site).buildCommand()
            val t0 = SystemClock.elapsedRealtime()
            val arr = EngineHost.siteSearch(source, query, count, args)
            Log.i(TAG, "search $source: ${arr?.length()} in ${SystemClock.elapsedRealtime() - t0} ms")
            if (arr != null) return@withContext buildList {
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    val id = e.str("id") ?: continue
                    val url = e.str("url") ?: continue
                    add(
                        SearchItem(
                            id = id,
                            url = url,
                            title = e.str("title") ?: L.s(R.string.untitled),
                            channel = e.str("channel"),
                            duration = e.num("duration"),
                            viewCount = e.num("views"),
                            thumbnail = e.str("thumbnail"),
                        )
                    )
                }
            }
            // worker padł: SoundCloud jeszcze zwykłą drogą, CDA nie ma jak
            if (source == "cda") throw IllegalStateException(L.s(R.string.search_failed))
        }
        val sc = source == "soundcloud"
        val prefix = if (sc) "scsearch" else "ytsearch"
        val site = if (sc) "https://soundcloud.com/" else "https://www.youtube.com/"
        val req = YoutubeDLRequest("$prefix$count:$query").common(site).apply {
            addOption("-J")
            addOption("--flat-playlist")
        }
        val o = jsonOut(exec(req, "search"))
        val entries = o.optJSONArray("entries") ?: JSONArray()
        buildList {
            for (i in 0 until entries.length()) {
                val e = entries.optJSONObject(i) ?: continue
                val id = e.str("id") ?: continue
                // SoundCloud daje w url adres API, do pokazania i przeglądarki lepszy zwykły link
                val url = (if (sc) e.str("webpage_url") else null)
                    ?: e.str("url")?.takeIf { it.startsWith("http") }
                    ?: "https://www.youtube.com/watch?v=$id"
                add(
                    SearchItem(
                        id = id,
                        url = url,
                        title = e.str("title") ?: L.s(R.string.untitled),
                        channel = e.str("channel") ?: e.str("uploader"),
                        duration = e.num("duration"),
                        viewCount = e.num("view_count"),
                        thumbnail = if (sc) e.str("thumbnail") ?: bestThumb(e) else "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                    )
                )
            }
        }
    }

    /** null jak nie ma albo nieaktualne */
    fun cachedInfo(url: String): MediaInfo? = InfoCache.get(url)

    /** czy przy pobieraniu bez zapisanego wyniku próbować najpierw lekkiego klienta */
    fun canQuickDownload(task: DownloadTask, s: AppSettings): Boolean =
        Sites.isYouTube(task.url) && !task.spec.playlist && !Links.isCollection(task.url) && s.playerClient.isBlank() &&
            !(task.spec.kind == DownloadKind.VIDEO && s.subtitles)

    /** szybki podgląd tylko dla pojedynczych filmów */
    fun supportsQuick(url: String): Boolean = Sites.isYouTube(url) && !Links.isCollection(url)

    /** Szybki podgląd jednym lekkim klientem. Może nie mieć wszystkich jakości, dlatego zawsze idzie za nim pełna analiza. */
    suspend fun quickInfo(url: String): MediaInfo = withContext(Dispatchers.IO) {
        Engine.awaitReady()
        val info = runInfo(url, null, ignoreNoFormats = false, quick = true, light = true, label = "quick")
        require(info.sizeByHeight.isNotEmpty() || info.audioSize != null) { "quick: no formats" }
        info
    }

    suspend fun fetchInfo(url: String, useWorker: Boolean = true): MediaInfo = withContext(Dispatchers.IO) {
        Engine.awaitReady()
        val light = Settings.current.lightAnalysis
        var complete = true
        val info = try {
            runInfo(url, null, ignoreNoFormats = false, light = light, useWorker = useWorker)
        } catch (e: Throwable) {
            if (!isFormatError(e)) throw e
            // domyślni nic nie dali -> inni klienci (już bez skrótów, live potrzebuje HLS),
            // a na koniec chociaż info o filmie (np. żeby dało się pobrać okładkę)
            try {
                runInfo(url, FALLBACK_CLIENTS, ignoreNoFormats = false, useWorker = useWorker)
            } catch (e2: Throwable) {
                if (!isFormatError(e2)) throw e2
                complete = false
                runInfo(url, FALLBACK_CLIENTS, ignoreNoFormats = true, useWorker = useWorker)
            }
        }
        if (complete) InfoCache.put(url, info)
        info
    }

    private suspend fun runInfo(
        url: String,
        client: String?,
        ignoreNoFormats: Boolean,
        quick: Boolean = false,
        light: Boolean = false,
        useWorker: Boolean = true,
        label: String = "info",
    ): MediaInfo {
        val collection = Links.isCollection(url)
        val req = YoutubeDLRequest(url).common(url, clientOverride = client, quick = quick, light = light).apply {
            addOption("-J")
            when {
                // inne strony: silnik sam wie co jest listą, a płaska lista nie rusza pojedynczych filmów
                !Sites.isYouTube(url) -> {
                    addOption("--flat-playlist")
                    addOption("--no-playlist")
                }
                collection -> addOption("--flat-playlist")
                else -> addOption("--no-playlist")
            }
            if (ignoreNoFormats) addOption("--ignore-no-formats-error")
        }
        val text = jsonText(exec(req, label, useWorker))
        val o = JSONObject(text)
        val info = parseInfo(o, url)
        val hasFormats = (o.optJSONArray("formats")?.length() ?: 0) > 0
        // pojedynczy film z formatami -> zapisuję, pobieranie ruszy bez drugiej analizy
        if (!collection && !ignoreNoFormats && !info.isLive && hasFormats) {
            PreparedInfo.save(url, text)
        }
        return info
    }

    data class StreamInfo(val video: String, val audio: String?, val userAgent: String?)

    data class ChannelFeed(
        val url: String,
        val name: String,
        val avatar: String?,
        val items: List<SearchItem>,
    )

    /** ostatnie filmy kanału (link do kanału albo do dowolnego filmu z niego) */
    suspend fun channelFeed(url: String, limit: Int = 15): ChannelFeed = withContext(Dispatchers.IO) {
        Engine.awaitReady()
        var channelUrl = url
        if (!Links.isChannel(url)) {
            // link do filmu -> najpierw ustalam kanał
            val req = YoutubeDLRequest(url).common(url).apply {
                addOption("--no-playlist")
                addOption("--skip-download")
                addOption("--print", "%(channel_url)s")
            }
            channelUrl = exec(req, "channel").lines().map { it.trim() }
                .firstOrNull { it.startsWith("http") } ?: error(L.s(R.string.err_no_channel))
        }
        channelUrl = channelUrl.trimEnd('/').removeSuffix("/videos").removeSuffix("/featured")
        val req = YoutubeDLRequest("$channelUrl/videos").common(channelUrl).apply {
            addOption("-J")
            addOption("--flat-playlist")
            addOption("--playlist-end", limit)
        }
        val o = jsonOut(exec(req, "feed"))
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

    /** strumień do oglądania online: jeden plik albo osobno obraz + dźwięk */
    suspend fun streamInfo(url: String): StreamInfo = withContext(Dispatchers.IO) {
        Engine.awaitReady()
        suspend fun run(client: String?): StreamInfo {
            val req = YoutubeDLRequest(url).common(url, clientOverride = client).apply {
                addOption("--no-playlist")
                addOption(
                    "-f",
                    "b[height<=1080][vcodec!=none][acodec!=none]/bv*[height<=1080]+ba/bv*+ba/b"
                )
                addOption("-S", "vcodec:h264,acodec:aac")
                addOption("-J")
            }
            val o = jsonOut(exec(req, "stream"))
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
        // vcodec/acodec: "none" = brak ścieżki, null = nieznany (częste przy HLS z innych stron)
        fun codec(f: JSONObject, k: String): String? = if (f.isNull(k)) null else f.optString(k).ifBlank { null }
        var audioSize: Long? = null
        var maxAbr = 0
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            if (codec(f, "vcodec") != "none") continue
            val ac = codec(f, "acodec")
            if (ac == "none") continue
            val abr = f.optDouble("abr", 0.0).toInt()
            if (abr > maxAbr) maxAbr = abr
            val size = f.num("filesize") ?: f.num("filesize_approx")
            if (size != null) audioSize = max(audioSize ?: 0L, size)
        }
        val videoSize = HashMap<Int, Long>()
        val fps = HashMap<Int, Int>()
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            val vc = codec(f, "vcodec")
            val ac = codec(f, "acodec")
            val w = f.optInt("width", 0)
            val h = f.optInt("height", 0)
            val isVideo = vc != "none" && (vc != null || h > 0)
            if (!isVideo || h <= 0) continue
            val p = if (w > 0) min(w, h) else h
            if (p < 144) continue
            val key = normalizeHeight(p)
            // plik z obrazem i dźwiękiem (częste na innych stronach) nie potrzebuje doliczania audio
            val size = (f.num("filesize") ?: f.num("filesize_approx"))
                ?.let { if (ac == "none") it + (audioSize ?: 0L) else it }
            if (size != null) videoSize[key] = max(videoSize[key] ?: 0L, size) else videoSize.putIfAbsent(key, 0L)
            val fr = f.optDouble("fps", 0.0).toInt()
            fps[key] = max(fps[key] ?: 0, fr)
        }
        // YT zawsze ma jakości, a gdy inna strona nie podaje wysokości, zostaje jedna opcja "najlepsza"
        val heights = videoSize.keys.sortedDescending().ifEmpty {
            if (Sites.isYouTube(url)) listOf(720, 480, 360) else emptyList()
        }
        val withAudio = videoSize.filterValues { it > 0 }
        val hasVideo = formats.length() == 0 || (0 until formats.length()).any { i ->
            formats.optJSONObject(i)?.let { codec(it, "vcodec") != "none" } == true
        }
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
            hasVideo = hasVideo,
        )
    }

    internal fun normalizeHeight(p: Int): Int {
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

    /** polecenie yt-dlp dla zadania */
    fun buildDownload(
        task: DownloadTask,
        outDir: File,
        s: AppSettings,
        clientOverride: String? = null,
        prepared: PreparedInfo.Prepared? = null,
        quickClient: Boolean = false,
    ): YoutubeDLRequest {
        val spec = task.spec
        // z zapisanym wynikiem bez URLa, silnik bierze wszystko z pliku
        val req = (if (prepared != null) YoutubeDLRequest(emptyList<String>()) else YoutubeDLRequest(task.url))
            .common(task.url, s, if (quickClient) QUICK_CLIENT else clientOverride)
        if (prepared != null) req.addOption("--load-info-json", prepared.file.absolutePath)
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
            // fragment: pobiera tylko zakres, cięcie co do klatki
            req.addOption("--download-sections", "*${spec.clipStart}-${spec.clipEnd}")
            // szybkie cięcie bez przekodowania, granice na keyframe'ach
            if (!s.fastClip) req.addOption("--force-keyframes-at-cuts")
        }

        when (spec.kind) {
            DownloadKind.VIDEO -> {
                // konkretne formaty z analizy jak są, a jak nie to zwykły wybór
                req.addOption("-f", (prepared?.formatSelector?.let { "$it/" } ?: "") + "bv*+ba/b/bv*+ba*/bv*")
                val sort = listOfNotNull(
                    spec.height.takeIf { it > 0 }?.let { "res:$it" },
                    "vcodec:h264,acodec:aac".takeIf { s.preferH264 },
                ).joinToString(",")
                if (sort.isNotEmpty()) req.addOption("-S", sort)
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
