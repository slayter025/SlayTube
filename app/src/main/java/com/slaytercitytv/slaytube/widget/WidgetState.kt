package com.slaytercitytv.slaytube.widget

import android.content.Context
import android.annotation.SuppressLint
import kotlin.time.Duration.Companion.milliseconds
import androidx.core.graphics.scale
import androidx.core.content.edit
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.appwidget.updateAll
import androidx.media3.common.C
import androidx.media3.common.Player
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/** Wczytuje obrazek do widżetu (miniatury, okładki). */
suspend fun loadWidgetBitmap(context: Context, url: String?, w: Int, h: Int): Bitmap? {
    url ?: return null
    return runCatching {
        val req = ImageRequest.Builder(context).data(url).size(w, h).allowHardware(false).build()
        (context.imageLoader.execute(req) as? SuccessResult)?.drawable?.toBitmap(w, h)
    }.getOrNull()
}

/** Stan mini odtwarzacza zapisywany przez serwis odtwarzania i czytany przez widżet. */
object PlayerWidgetState {
    data class Snapshot(
        val active: Boolean,
        val title: String,
        val artist: String,
        val playing: Boolean,
        val position: Long,
        val duration: Long,
        val hasPrevious: Boolean,
        val hasNext: Boolean,
    ) {
        val progress: Float get() = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastSave = 0L
    private var lastArtKey: String? = null
    private var pending: Job? = null

    private fun prefs(context: Context) = context.getSharedPreferences("widget_player", Context.MODE_PRIVATE)
    fun artFile(context: Context) = File(context.filesDir, "widget_art.png")

    fun read(context: Context): Snapshot {
        val p = prefs(context)
        return Snapshot(
            active = p.getBoolean("active", false),
            title = p.getString("title", "").orEmpty(),
            artist = p.getString("artist", "").orEmpty(),
            playing = p.getBoolean("playing", false),
            position = p.getLong("position", 0),
            duration = p.getLong("duration", 0),
            hasPrevious = p.getBoolean("hasPrev", false),
            hasNext = p.getBoolean("hasNext", false),
        )
    }

    fun readArtwork(context: Context): Bitmap? {
        val f = artFile(context)
        return if (f.exists()) runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() else null
    }

    /** Wywoływane na wątku głównym przy zmianach odtwarzacza. */
    fun onPlayerChanged(context: Context, player: Player, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSave < 700) {
            if (pending?.isActive != true) {
                pending = scope.launch {
                    delay(800.milliseconds)
                    launch(Dispatchers.Main) { onPlayerChanged(context, player, force = true) }
                }
            }
            return
        }
        lastSave = now
        val m = player.mediaMetadata
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        prefs(context).edit {
            putBoolean("active", player.mediaItemCount > 0)
            putString("title", m.title?.toString().orEmpty())
            putString("artist", m.artist?.toString().orEmpty())
            putBoolean("playing", player.isPlaying)
            putLong("position", player.currentPosition.coerceAtLeast(0))
            putLong("duration", duration)
            putBoolean("hasPrev", player.hasPreviousMediaItem())
            putBoolean("hasNext", player.hasNextMediaItem())
        }

        val data = m.artworkData
        val uri = m.artworkUri?.toString()
        val key = data?.contentHashCode()?.toString() ?: uri ?: "none"
        val artChanged = key != lastArtKey
        lastArtKey = key
        val app = context.applicationContext
        scope.launch {
            if (artChanged) {
                val bmp = when {
                    data != null -> runCatching { BitmapFactory.decodeByteArray(data, 0, data.size) }.getOrNull()
                        ?.let { it.scale(256, 256 * it.height / it.width.coerceAtLeast(1)) }
                    uri != null -> loadWidgetBitmap(app, uri, 256, 256)
                    else -> null
                }
                val f = artFile(app)
                if (bmp != null) runCatching { f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                else f.delete()
            }
            runCatching { PlayerWidget().updateAll(app) }
        }
    }

    fun onPlayerReleased(context: Context) {
        prefs(context).edit {
            putBoolean("active", false)
            putBoolean("playing", false)
        }
        val app = context.applicationContext
        scope.launch { runCatching { PlayerWidget().updateAll(app) } }
    }
}

/** Odświeżanie widżetów po zmianach w danych aplikacji (z ograniczeniem częstotliwości). */
// Trzyma tylko applicationContext (żyje tyle co aplikacja), więc nie ma wycieku pamięci
@SuppressLint("StaticFieldLeak")
object WidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var downloadsJob: Job? = null
    private var lastProgress = 0L
    private lateinit var app: Context

    fun init(context: Context) {
        app = context.applicationContext
    }

    /** important = zmiana statusu / zapis (odświeża też "ostatnio pobrane" i statystyki). */
    fun onDownloadsChanged(important: Boolean) {
        if (!::app.isInitialized) return
        val now = System.currentTimeMillis()
        if (!important && now - lastProgress < 2500) return
        lastProgress = now
        downloadsJob?.cancel()
        downloadsJob = scope.launch {
            delay(if (important) 300.milliseconds else 100.milliseconds)
            runCatching { ProgressWidget().updateAll(app) }
            if (important) {
                runCatching { RecentWidget().updateAll(app) }
                runCatching { StatsWidget().updateAll(app) }
            }
        }
    }

    fun onFeedChanged() {
        if (!::app.isInitialized) return
        scope.launch { runCatching { FeedWidget().updateAll(app) } }
    }
}
