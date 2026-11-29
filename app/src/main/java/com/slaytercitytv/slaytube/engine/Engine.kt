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

/**
 * Silnik: youtubedl-android osadza Pythona, yt-dlp (z jego ekstraktorem YouTube) i ffmpeg.
 * Przy starcie aplikacja może sama zaktualizować yt-dlp do najnowszej wersji z GitHuba,
 * dzięki czemu zawsze działa aktualny kod z yt_dlp/extractor/youtube.
 */
// Trzyma tylko applicationContext (żyje tyle co aplikacja), więc nie ma wycieku pamięci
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
    private lateinit var app: Context

    fun start(context: Context) {
        app = context.applicationContext
        scope.launch {
            try {
                YoutubeDL.getInstance().init(app)
                FFmpeg.getInstance().init(app)
                _state.value = State.Ready(YoutubeDL.getInstance().version(app))
                val dayMs = 12L * 60 * 60 * 1000
                if (Settings.current.autoUpdate && System.currentTimeMillis() - Settings.lastUpdateCheck > dayMs) {
                    runCatching { update(silent = true) }
                }
            } catch (e: Throwable) {
                _state.value = State.Error(cleanError(e))
            }
        }
    }

    fun version(): String? = (state.value as? State.Ready)?.version

    @Volatile private var mediaVersionCache: String? = null

    /** Wersja modułu multimediów, odczytana z diagnostyki silnika (wynik jest zapamiętywany). */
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

    /** Aktualizuje yt-dlp. Zwraca komunikat dla użytkownika. */
    suspend fun update(silent: Boolean = false): String = withContext(Dispatchers.IO) {
        awaitReady()
        updateMutex.withLock {
            val ytdl = YoutubeDL.getInstance()
            val previous = ytdl.version(app)
            _state.value = State.Updating
            try {
                val channel = if (Settings.current.nightly) YoutubeDL.UpdateChannel.NIGHTLY
                else YoutubeDL.UpdateChannel.STABLE
                val status = ytdl.updateYoutubeDL(app, channel)
                Settings.lastUpdateCheck = System.currentTimeMillis()
                val v = ytdl.version(app)
                _state.value = State.Ready(v)
                if (status == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) L.s(R.string.engine_up_to_date, v ?: "")
                else L.s(R.string.engine_updated, v ?: "")
            } catch (e: Throwable) {
                _state.value = State.Ready(previous)
                if (silent) "" else throw IllegalStateException(L.s(R.string.engine_update_failed, cleanError(e)))
            }
        }
    }
}
