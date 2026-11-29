package com.slaytercitytv.slaytube.update

import android.content.Context
import androidx.core.content.edit
import androidx.core.net.toUri
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.slaytercitytv.slaytube.util.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Wydanie aplikacji opublikowane w GitHub Releases. */
data class AppRelease(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSize: Long,
    val pageUrl: String,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: AppRelease) : UpdateState
    data class Downloading(val release: AppRelease, val progress: Float) : UpdateState
    data class Ready(val release: AppRelease, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Sprawdza najnowsze wydanie w repozytorium GitHub, pobiera APK pasujący do procesora
 * telefonu i otwiera systemowy instalator. Bez kluczy i logowania (publiczne API GitHuba).
 */
object AppUpdater {
    private const val PREFS = "app_update"
    private const val CHECK_EVERY = 24L * 60 * 60 * 1000

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** Czy pokazać okno z nową wersją (po automatycznym sprawdzeniu). */
    private val _prompt = MutableStateFlow<AppRelease?>(null)
    val prompt: StateFlow<AppRelease?> = _prompt.asStateFlow()

    fun dismissPrompt() {
        _prompt.value = null
    }

    /** Automatyczne sprawdzenie najwyżej raz na dobę; nowa wersja pokazuje okno. */
    suspend fun autoCheck(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getLong("last_check", 0)
        if (System.currentTimeMillis() - last < CHECK_EVERY) return
        prefs.edit { putLong("last_check", System.currentTimeMillis()) }
        val r = runCatching { fetchLatest() }.getOrNull() ?: return
        if (isNewer(r.version, AppConfig.versionName(context))) {
            _state.value = UpdateState.Available(r)
            _prompt.value = r
        }
    }

    /** Ręczne sprawdzenie z ustawień. */
    suspend fun check(context: Context): UpdateState {
        _state.value = UpdateState.Checking
        val result = try {
            val r = fetchLatest()
            if (r != null && isNewer(r.version, AppConfig.versionName(context))) UpdateState.Available(r) else UpdateState.UpToDate
        } catch (e: Throwable) {
            UpdateState.Failed(e.message ?: e.javaClass.simpleName)
        }
        _state.value = result
        if (result is UpdateState.Available) _prompt.value = result.release
        return result
    }

    private suspend fun fetchLatest(): AppRelease? = withContext(Dispatchers.IO) {
        val conn = (URL("https://api.github.com/repos/${AppConfig.GITHUB_REPO}/releases/latest").openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "SlayTube-Android")
        }
        try {
            if (conn.responseCode == 404) return@withContext null // brak wydań
            if (conn.responseCode !in 200..299) error("GitHub HTTP ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.optString("tag_name").trim()
            val assets = json.optJSONArray("assets") ?: return@withContext null
            val apks = (0 until assets.length()).map { assets.getJSONObject(it) }
                .filter { it.optString("name").endsWith(".apk", ignoreCase = true) }
            if (apks.isEmpty()) return@withContext null
            // Najpierw APK dla procesora telefonu, potem uniwersalny, na końcu cokolwiek
            val abis = Build.SUPPORTED_ABIS.toList()
            val pick = abis.firstNotNullOfOrNull { abi -> apks.firstOrNull { it.optString("name").contains(abi, true) } }
                ?: apks.firstOrNull { it.optString("name").contains("universal", true) }
                ?: apks.first()
            AppRelease(
                version = tag.removePrefix("v").removePrefix("V"),
                notes = json.optString("body").trim(),
                apkUrl = pick.optString("browser_download_url"),
                apkName = pick.optString("name"),
                apkSize = pick.optLong("size"),
                pageUrl = json.optString("html_url", AppConfig.GITHUB_URL + "/releases"),
            )
        } finally {
            conn.disconnect()
        }
    }

    /** Porównanie wersji typu 1.2.3 (brakujące części = 0, tekst po myślniku pomijany). */
    fun isNewer(remote: String, local: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val a = parts(remote)
        val b = parts(local)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    suspend fun download(context: Context, release: AppRelease) {
        _state.value = UpdateState.Downloading(release, 0f)
        try {
            val file = withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
                val out = File(dir, "SlayTube-${release.version}.apk")
                var url = URL(release.apkUrl)
                var conn: HttpURLConnection
                // GitHub przekierowuje na serwer z plikami
                var hops = 0
                while (true) {
                    conn = (url.openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        setRequestProperty("User-Agent", "SlayTube-Android")
                    }
                    val code = conn.responseCode
                    if (code in 300..399 && hops < 5) {
                        url = URL(url, conn.getHeaderField("Location"))
                        conn.disconnect()
                        hops++
                        continue
                    }
                    if (code !in 200..299) error("HTTP $code")
                    break
                }
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
                conn.inputStream.use { input ->
                    out.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var lastEmit = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            done += n
                            val now = System.currentTimeMillis()
                            if (total > 0 && now - lastEmit > 150) {
                                lastEmit = now
                                _state.value = UpdateState.Downloading(release, (done.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                conn.disconnect()
                out
            }
            _state.value = UpdateState.Ready(release, file)
            install(context, file)
        } catch (e: Throwable) {
            _state.value = UpdateState.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, ("package:" + context.packageName).toUri())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** Otwiera instalator; bez zgody na instalowanie najpierw otwiera ustawienia tej zgody. */
    fun install(context: Context, file: File) {
        if (!canInstall(context)) {
            openInstallPermission(context)
            return
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun reset() {
        if (_state.value !is UpdateState.Downloading) _state.value = UpdateState.Idle
    }
}
