package com.slaytercitytv.slaytube.engine

import android.content.Context
import android.util.Log
import com.slaytercitytv.slaytube.data.AppSettings
import com.slaytercitytv.slaytube.data.DownloadKind
import com.slaytercitytv.slaytube.data.DownloadTask
import com.slaytercitytv.slaytube.sites.Sites
import org.json.JSONObject
import java.io.File

/**
 * Zapisany wynik analizy do użycia przy pobieraniu (--load-info-json).
 * Silnik ma od razu adresy plików i nie pyta YT drugi raz.
 * Jak adresy wygasną, yt-dlp sam robi analizę od nowa.
 */
object PreparedInfo {
    private const val TAG = "SlayEngine"
    /** linki YT żyją ok. 6h, biorę z zapasem */
    private const val TTL = 4 * 60 * 60 * 1000L
    private const val MAX_FILES = 30

    private lateinit var dir: File

    fun init(context: Context) {
        dir = File(context.noBackupFilesDir, "prepared-info").apply { mkdirs() }
    }

    /** plik dla silnika + ewentualnie konkretne format id */
    class Prepared(val file: File, val formatSelector: String?)

    /** zapis surowego JSONa z analizy pojedynczego filmu */
    fun save(url: String, json: String) {
        if (!::dir.isInitialized) return
        val id = InfoCache.keyFor(url)
        runCatching {
            val tmp = File(dir, "$id.json.tmp")
            tmp.writeText(json)
            if (!tmp.renameTo(File(dir, "$id.json"))) tmp.delete()
            val files = dir.listFiles()?.filter { it.name.endsWith(".json") }.orEmpty()
            if (files.size > MAX_FILES) {
                files.sortedBy { it.lastModified() }.take(files.size - MAX_FILES).forEach { it.delete() }
            }
        }.onFailure { Log.w(TAG, "prepared save failed", it) }
    }

    /** Plik dla zadania albo null (brak, za stary, nie ma tej jakości) -> wtedy normalna ścieżka */
    fun prepare(task: DownloadTask, target: File, s: AppSettings): Prepared? {
        if (!::dir.isInitialized) return null
        val spec = task.spec
        if (spec.playlist) return null
        // napisy (np. auto tłumaczenia) mogą potrzebować pełnej analizy
        if (spec.kind == DownloadKind.VIDEO && s.subtitles) return null
        val id = InfoCache.keyFor(task.url)
        val src = File(dir, "$id.json")
        if (!src.isFile || System.currentTimeMillis() - src.lastModified() > TTL) return null
        return try {
            val text = src.readText()
            val o = JSONObject(text)
            if (o.optBoolean("is_live") || o.optString("live_status") == "is_live") return null
            val formats = o.optJSONArray("formats") ?: return null
            var selector: String? = null
            // 0 = "najlepsza", wtedy nie ma czego sprawdzać
            if (spec.kind == DownloadKind.VIDEO && spec.height > 0) {
                var bestVideo: JSONObject? = null
                var bestAudio: JSONObject? = null
                var heightFound = false
                for (i in 0 until formats.length()) {
                    val f = formats.optJSONObject(i) ?: continue
                    val vcodec = f.optString("vcodec", "none")
                    val acodec = f.optString("acodec", "none")
                    val fid = f.optString("format_id")
                    if (fid.isBlank() || f.optBoolean("has_drm")) continue
                    if (vcodec != "none" && vcodec.isNotBlank()) {
                        val w = f.optInt("width", 0)
                        val h = f.optInt("height", 0)
                        if (h <= 0) continue
                        val p = if (w > 0) minOf(w, h) else h
                        if (YtDlp.normalizeHeight(p) != spec.height) continue
                        heightFound = true
                        // konkretny format tylko dla h264, tak jak w ustawieniach
                        if (s.preferH264 && acodec == "none" && vcodec.startsWith("avc1") &&
                            f.optDouble("tbr", 0.0) > (bestVideo?.optDouble("tbr", 0.0) ?: -1.0)
                        ) bestVideo = f
                    } else if (acodec != "none" && acodec.isNotBlank() && acodec.startsWith("mp4a") &&
                        !fid.contains("drc")
                    ) {
                        val cur = bestAudio
                        val better = cur == null ||
                            f.optInt("language_preference", -1) > cur.optInt("language_preference", -1) ||
                            (f.optInt("language_preference", -1) == cur.optInt("language_preference", -1) &&
                                f.optDouble("abr", 0.0) > cur.optDouble("abr", 0.0))
                        if (better) bestAudio = f
                    }
                }
                // w zapisanym wyniku nie ma tej jakości (np. był tylko szybki podgląd)
                if (!heightFound) return null
                val v = bestVideo?.optString("format_id")
                val a = bestAudio?.optString("format_id")
                if (s.preferH264 && Sites.isYouTube(task.url) && v != null && a != null) selector = "$v+$a"
            }
            target.parentFile?.mkdirs()
            target.writeText(text)
            Prepared(target, selector)
        } catch (e: Throwable) {
            Log.w(TAG, "prepared info unusable", e)
            null
        }
    }
}
