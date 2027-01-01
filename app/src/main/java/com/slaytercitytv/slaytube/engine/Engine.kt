package com.slaytercitytv.slaytube.engine

import android.content.Context
import android.annotation.SuppressLint
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.cleanError
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Silnik: youtubedl-android (python, yt-dlp, ffmpeg), z aktualizacją yt-dlp z GitHuba */
// tylko applicationContext, więc leaka nie ma
@SuppressLint("StaticFieldLeak")
object Engine {
    sealed interface State {
        data object Initializing : State
        data class Ready(val version: String?) : State
        data object Updating : State
        data class Error(val message: String) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<State>(State.Initializing)
    val state: StateFlow<State> = _state.asStateFlow()
    private val updateMutex = Mutex()

    /** nowa wersja silnika czekająca na zgodę */
    private val _offer = MutableStateFlow<String?>(null)
    val offer: StateFlow<String?> = _offer.asStateFlow()

    fun dismissOffer() {
        _offer.value = null
    }

    /** aktualizacja w tle silnika, niezależnie od zamykanego okna */
    fun updateInBackground(onResult: (String) -> Unit) {
        scope.launch {
            val msg = runCatching { update() }.getOrElse { it.message ?: L.s(R.string.engine_update_failed_generic) }
            withContext(Dispatchers.Main) { if (msg.isNotBlank()) onResult(msg) }
        }
    }
    private lateinit var app: Context

    fun start(context: Context) {
        app = context.applicationContext
        scope.launch {
            try {
                YoutubeDL.getInstance().init(app)
                FFmpeg.getInstance().init(app)
                _state.value = State.Ready(YoutubeDL.getInstance().version(app))
                // rozpakowanie (raz po instalacji / update) + rozgrzanie workera
                EngineHost.prepare()
                EngineHost.warmUp()
                val dayMs = 12L * 60 * 60 * 1000
                if (Settings.current.autoUpdate && System.currentTimeMillis() - Settings.lastUpdateCheck > dayMs) {
                    if (Settings.current.engineAsk) {
                        Settings.lastUpdateCheck = System.currentTimeMillis()
                        val latest = runCatching { latestVersion() }.getOrNull()
                        val current = YoutubeDL.getInstance().version(app)
                        if (latest != null && isNewer(latest, current)) _offer.value = latest
                    } else {
                        runCatching { update(silent = true) }
                    }
                }
            } catch (e: Throwable) {
                _state.value = State.Error(cleanError(e))
            }
        }
    }

    fun version(): String? = (state.value as? State.Ready)?.version

    /** najnowsza wersja z GitHuba, bez instalowania */
    private fun latestVersion(): String? {
        val repo = if (Settings.current.nightly) "yt-dlp/yt-dlp-nightly-builds" else "yt-dlp/yt-dlp"
        val conn = java.net.URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as java.net.HttpURLConnection
        return try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            if (conn.responseCode !in 200..299) return null
            org.json.JSONObject(conn.inputStream.bufferedReader().readText()).optString("tag_name").ifBlank { null }
        } finally {
            conn.disconnect()
        }
    }

    /** wersje w formacie 2026.12.12(.123456) */
    private fun isNewer(latest: String, current: String?): Boolean {
        current ?: return true
        val a = latest.split('.').map { it.toLongOrNull() ?: 0 }
        val b = current.split('.').map { it.toLongOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    @Volatile private var mediaVersionCache: String? = null

    /** wersja ffmpeg wyciągnięta z -v, cache'owana */
    suspend fun mediaModuleVersion(): String? = withContext(Dispatchers.IO) {
        mediaVersionCache?.let { return@withContext it }
        awaitReady()
        val req = com.yausername.youtubedl_android.YoutubeDLRequest(emptyList()).apply { addOption("-v") }
        val text = try {
            val r = YoutubeDL.getInstance().execute(req)
            r.err + "\n" + r.out
        } catch (e: Throwable) {
            e.message.orEmpty()
        }
        Regex("""exe versions:.*?ffmpeg\s+([\w.\-]+)""", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)
            ?.substringBefore("-")
            ?.also { mediaVersionCache = it }
    }

    suspend fun awaitReady() {
        val s = state.first { it is State.Ready || it is State.Error }
        if (s is State.Error) throw IllegalStateException(L.s(R.string.engine_failed, s.message))
    }

    /** update yt-dlp, zwraca tekst dla usera */
    suspend fun update(silent: Boolean = false): String = withContext(Dispatchers.IO) {
        awaitReady()
        updateMutex.withLock {
            val ytdl = YoutubeDL.getInstance()
            val previous = ytdl.version(app)
            _state.value = State.Updating
            try {
                val channel = if (Settings.current.nightly) YoutubeDL.UpdateChannel.NIGHTLY
                else YoutubeDL.UpdateChannel.STABLE
                // worker siedzi na plikach silnika, więc na czas update go ubijam
                EngineHost.shutdown()
                val status = EngineHost.exclusive { ytdl.updateYoutubeDL(app, channel) }
                Settings.lastUpdateCheck = System.currentTimeMillis()
                val v = ytdl.version(app)
                _state.value = State.Ready(v)
                if (status == YoutubeDL.UpdateStatus.DONE) {
                    InfoCache.clear()
                    scope.launch {
                        EngineHost.prepare()
                        EngineHost.warmUp()
                    }
                } else {
                    EngineHost.warmUp()
                }
                if (status == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) L.s(R.string.engine_up_to_date, v ?: "")
                else L.s(R.string.engine_updated, v ?: "")
            } catch (e: Throwable) {
                _state.value = State.Ready(previous)
                scope.launch {
                    EngineHost.prepare()
                    EngineHost.warmUp()
                }
                if (silent) "" else throw IllegalStateException(L.s(R.string.engine_update_failed, cleanError(e)))
            }
        }
    }
}
