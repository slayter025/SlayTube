package com.slaytercitytv.slaytube.engine

import kotlinx.coroutines.withTimeoutOrNull
import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Przyspieszacze silnika:
 * 1. yt-dlp rozpakowany z zipa do folderu -> python zapisuje .pyc i startuje szybciej (pobieranie też)
 * 2. stały proces pythona w tle do analizy / szukania, bez startu od zera za każdym razem
 * Jak coś się wysypie, wszystko wraca do zwykłej ścieżki z biblioteki.
 */
// tylko applicationContext, więc leaka nie ma
@SuppressLint("StaticFieldLeak")
object EngineHost {
    private const val TAG = "SlayEngine"
    private const val MARK = "@@SLAY@@"
    private const val SCRIPT_ASSET = "slay_engine.py"
    private const val IDLE_MS = 8 * 60 * 1000L
    private const val START_TIMEOUT_MS = 90_000L

    private lateinit var app: Context
    private lateinit var python: File
    private lateinit var quickJs: File
    private lateinit var ffmpeg: File
    private lateinit var ytdlpDir: File
    private lateinit var script: File
    private lateinit var env: Map<String, String>

    @Volatile var initialized = false
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prepareLock = Mutex()
    private val workerLock = Mutex()
    private val seq = AtomicLong()

    private var proc: Process? = null
    private var writer: BufferedWriter? = null
    private var lines: Channel<String>? = null
    private var idleJob: Job? = null
    private val stderrTail = ArrayDeque<String>()

    /** plik (zip) albo folder silnika, tego używa biblioteka */
    private val engineBin get() = File(ytdlpDir, YoutubeDL.ytdlpBin)
    private val zipBackup get() = File(ytdlpDir, "yt-dlp.zip")

    fun init(context: Context) {
        if (initialized) return
        app = context.applicationContext
        val base = File(app.noBackupFilesDir, YoutubeDL.baseName)
        val packages = File(base, "packages")
        val nativeDir = File(app.applicationInfo.nativeLibraryDir)
        python = File(nativeDir, "libpython.so")
        quickJs = File(nativeDir, "libqjs.so")
        ffmpeg = File(nativeDir, "libffmpeg.so")
        ytdlpDir = File(base, YoutubeDL.ytdlpDirName)
        val pythonDir = File(packages, "python")
        env = mapOf(
            "LD_LIBRARY_PATH" to listOf("python", "ffmpeg", "aria2c")
                .joinToString(":") { File(packages, it).absolutePath + "/usr/lib" },
            "SSL_CERT_FILE" to pythonDir.absolutePath + "/usr/etc/tls/cert.pem",
            "PATH" to System.getenv("PATH") + ":" + nativeDir.absolutePath,
            "PYTHONHOME" to pythonDir.absolutePath + "/usr",
            "HOME" to pythonDir.absolutePath + "/usr",
            "TMPDIR" to app.cacheDir.absolutePath,
            "PYTHONUTF8" to "1",
            "PYTHONIOENCODING" to "utf-8",
        )
        script = File(File(app.noBackupFilesDir, "slaytube-engine").apply { mkdirs() }, SCRIPT_ASSET)
        runCatching {
            val bytes = app.assets.open(SCRIPT_ASSET).use { it.readBytes() }
            if (!script.exists() || !script.readBytes().contentEquals(bytes)) script.writeBytes(bytes)
        }.onFailure { Log.w(TAG, "script copy failed", it) }
        initialized = python.exists() && script.exists()
    }

    /** quickjs do rozwiązywania challenge'y odtwarzacza YT */
    fun quickJsPath(): String = quickJs.absolutePath

    /** to samo co biblioteka dokleja do każdego wywołania */
    fun libraryArgs(): List<String> = listOf(
        "--js-runtimes", "quickjs:" + quickJs.absolutePath,
        "--ffmpeg-location", ffmpeg.absolutePath,
    )

    // --- rozpakowanie ---

    /** czy silnik chodzi z folderu */
    fun isUnpacked(): Boolean = initialized && engineBin.isDirectory

    /** Rozpakowanie zipa do folderu (po instalacji i każdym update). Jak się nie uda, zostaje zip. */
    suspend fun prepare() = withContext(Dispatchers.IO) {
        if (!initialized) return@withContext
        prepareLock.withLock {
            val bin = engineBin
            // folder rozwalony -> wracam do zipa
            if (bin.isDirectory && !File(bin, "__main__.py").isFile) {
                bin.deleteRecursively()
                if (zipBackup.isFile) zipBackup.renameTo(bin)
            }
            if (!bin.isFile) return@withLock
            val tmp = File(ytdlpDir, ".unpack")
            tmp.deleteRecursively()
            val t0 = System.currentTimeMillis()
            try {
                runScript(listOf("unpack", bin.absolutePath, tmp.absolutePath), 120)
                // pierwsze importy od razu zapisują .pyc
                runCatching { runScript(listOf("warm", tmp.absolutePath), 180) }
                zipBackup.delete()
                if (!bin.renameTo(zipBackup)) error("rename zip")
                if (!tmp.renameTo(bin)) {
                    zipBackup.renameTo(bin)
                    error("rename dir")
                }
                Log.i(TAG, "engine unpacked in ${System.currentTimeMillis() - t0} ms")
            } catch (e: Throwable) {
                Log.w(TAG, "unpack failed, keeping zip", e)
                tmp.deleteRecursively()
                if (!engineBin.exists() && zipBackup.isFile) zipBackup.renameTo(engineBin)
            }
        }
    }

    private fun runScript(args: List<String>, timeoutSec: Long) {
        val pb = ProcessBuilder(listOf(python.absolutePath, script.absolutePath) + args)
            .redirectErrorStream(true)
        pb.environment().putAll(env)
        val p = pb.start()
        val out = StringBuilder()
        val reader = Thread { runCatching { p.inputStream.bufferedReader().forEachLine { out.appendLine(it) } } }
        reader.start()
        if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) {
            p.destroy()
            error("timeout: ${args.first()}")
        }
        reader.join(2000)
        if (p.exitValue() != 0) error("${args.first()} failed: ${out.toString().takeLast(600)}")
    }

    // --- stały proces ---

    class Result(val out: String, val err: String, val ms: Long)

    /** odpalam proces zawczasu, żeby pierwsza analiza nie czekała na pythona */
    fun warmUp() {
        if (!isUnpacked()) return
        scope.launch {
            if (!workerLock.tryLock()) return@launch
            try {
                runCatching { ensureStarted() }.onFailure { Log.w(TAG, "warm-up failed", it) }
            } finally {
                workerLock.unlock()
                scheduleIdle()
            }
        }
    }

    /**
     * Polecenie w stałym procesie. null = zajęty / niedostępny, wtedy wołający idzie zwykłą ścieżką.
     * Błędy yt-dlp (np. prywatny film) lecą jako YoutubeDLException, tak jak z biblioteki.
     */
    suspend fun tryExecute(args: List<String>, timeoutMs: Long = 120_000): Result? {
        if (!isUnpacked()) return null
        if (!workerLock.tryLock()) return null
        try {
            idleJob?.cancel()
            try {
                withContext(Dispatchers.IO) { ensureStarted() }
            } catch (e: CancellationException) {
                kill()
                if (e !is TimeoutCancellationException) throw e
                return null
            } catch (e: Throwable) {
                Log.w(TAG, "worker start failed", e)
                kill()
                return null
            }
            val id = seq.incrementAndGet()
            val request = JSONObject().put("id", id).put("args", JSONArray(args)).toString()
            val reply = try {
                withContext(Dispatchers.IO) {
                    writer!!.apply { write(request); write("\n"); flush() }
                }
                withTimeout(timeoutMs) { awaitReply(id) }
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "worker timeout")
                kill()
                return null
            } catch (e: CancellationException) {
                // anulowane (np. zamknięty panel) -> ubijam i od razu stawiam nowy
                kill()
                warmUpLater()
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "worker died: ${synchronized(stderrTail) { stderrTail.joinToString("\n") }.takeLast(400)}", e)
                kill()
                return null
            }
            val code = reply.optInt("code", 1)
            val out = reply.optString("out")
            val err = reply.optString("err")
            if (code != 0) throw YoutubeDLException(err.ifBlank { "exit $code" })
            return Result(out, err, reply.optLong("ms"))
        } finally {
            workerLock.unlock()
            scheduleIdle()
        }
    }

    /**
     * Nazwa ekstraktora, który obsługuje link (bez sieci, ułamek sekundy).
     * null = żaden konkretny serwis albo proces zajęty / niedostępny.
     */
    suspend fun match(url: String, wait: Boolean = false): String? {
        if (!isUnpacked()) return null
        // wait = poczekaj chwilę na wolny proces (np. przycisk w przeglądarce), inaczej od razu null
        if (wait) {
            if (withTimeoutOrNull(15_000) { workerLock.lock() } == null) return null
        } else if (!workerLock.tryLock()) return null
        try {
            idleJob?.cancel()
            return try {
                withContext(Dispatchers.IO) { ensureStarted() }
                val id = seq.incrementAndGet()
                val request = JSONObject().put("id", id).put("cmd", "match").put("url", url).toString()
                withContext(Dispatchers.IO) { writer!!.apply { write(request); write("\n"); flush() } }
                val reply = withTimeout(10_000) { awaitReply(id) }
                if (reply.isNull("match")) null else reply.optString("match").ifBlank { null }
            } catch (e: TimeoutCancellationException) {
                kill()
                null
            } catch (e: CancellationException) {
                kill()
                warmUpLater()
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "match failed", e)
                kill()
                null
            }
        } finally {
            workerLock.unlock()
            scheduleIdle()
        }
    }

    /** wynik testu połączenia: ip i kraj, jakie widzą serwisy */
    class NetTest(val ip: String?, val country: String?, val error: String?)

    /** test połączenia (z proxy albo bez), czeka aż proces będzie wolny */
    suspend fun netTest(proxy: String?): NetTest {
        if (!isUnpacked()) return NetTest(null, null, "engine not ready")
        return workerLock.withLock {
            idleJob?.cancel()
            try {
                withContext(Dispatchers.IO) { ensureStarted() }
                val id = seq.incrementAndGet()
                val request = JSONObject().put("id", id).put("cmd", "nettest").put("proxy", proxy ?: "").toString()
                withContext(Dispatchers.IO) { writer!!.apply { write(request); write("\n"); flush() } }
                val r = withTimeout(40_000) { awaitReply(id) }
                if (r.optBoolean("ok")) NetTest(r.optString("ip").ifBlank { null }, r.optString("loc").ifBlank { null }, null)
                else NetTest(null, null, r.optString("error").ifBlank { "error" })
            } catch (e: TimeoutCancellationException) {
                kill()
                NetTest(null, null, "timeout")
            } catch (e: CancellationException) {
                kill()
                throw e
            } catch (e: Throwable) {
                kill()
                NetTest(null, null, e.message ?: "error")
            } finally {
                scheduleIdle()
            }
        }
    }

    /**
     * Wyszukiwanie na SoundCloud / CDA przez stały proces.
     * Zwraca tablicę wyników albo rzuca wyjątek z treścią błędu; null gdy worker niedostępny.
     */
    suspend fun siteSearch(source: String, query: String, count: Int, args: List<String>): org.json.JSONArray? {
        if (!isUnpacked()) return null
        return workerLock.withLock {
            idleJob?.cancel()
            try {
                withContext(Dispatchers.IO) { ensureStarted() }
                val id = seq.incrementAndGet()
                val request = JSONObject().put("id", id).put("cmd", "search").put("source", source)
                    .put("query", query).put("n", count).put("args", org.json.JSONArray(args)).toString()
                withContext(Dispatchers.IO) { writer!!.apply { write(request); write("\n"); flush() } }
                val r = withTimeout(60_000) { awaitReply(id) }
                if (r.optBoolean("ok")) r.optJSONArray("items") ?: org.json.JSONArray()
                else throw YoutubeDLException(r.optString("error").ifBlank { "search error" })
            } catch (e: TimeoutCancellationException) {
                kill()
                throw YoutubeDLException("timeout")
            } catch (e: CancellationException) {
                kill()
                throw e
            } catch (e: YoutubeDLException) {
                throw e
            } catch (e: Throwable) {
                kill()
                null
            } finally {
                scheduleIdle()
            }
        }
    }

    private suspend fun awaitReply(id: Long): JSONObject {
        val ch = lines ?: error("no worker")
        while (true) {
            val line = ch.receive()
            val o = JSONObject(line)
            if (o.optLong("id", -1) == id) return o
        }
    }

    private suspend fun ensureStarted() {
        if (proc?.isAlive == true && writer != null) return
        kill()
        val pb = ProcessBuilder(python.absolutePath, script.absolutePath, "serve", engineBin.absolutePath)
        pb.environment().putAll(env)
        val p = pb.start()
        val ch = Channel<String>(Channel.UNLIMITED)
        Thread({
            runCatching {
                p.inputStream.bufferedReader(Charsets.UTF_8).forEachLine { l ->
                    if (l.startsWith(MARK)) ch.trySend(l.substring(MARK.length))
                }
            }
            ch.close()
        }, "slay-engine-out").apply { isDaemon = true }.start()
        Thread({
            runCatching {
                p.errorStream.bufferedReader().forEachLine { l ->
                    synchronized(stderrTail) {
                        stderrTail.addLast(l)
                        while (stderrTail.size > 40) stderrTail.removeFirst()
                    }
                }
            }
        }, "slay-engine-err").apply { isDaemon = true }.start()
        proc = p
        lines = ch
        writer = BufferedWriter(OutputStreamWriter(p.outputStream, Charsets.UTF_8))
        val t0 = System.currentTimeMillis()
        val ready = withTimeout(START_TIMEOUT_MS) { JSONObject(ch.receive()) }
        if (!ready.optBoolean("ready")) {
            kill()
            error("worker not ready: ${ready.optString("error")}")
        }
        Log.i(TAG, "worker ready in ${System.currentTimeMillis() - t0} ms (${ready.optString("version")})")
    }

    private fun warmUpLater() {
        scope.launch {
            delay(300)
            warmUp()
        }
    }

    private fun scheduleIdle() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(IDLE_MS)
            workerLock.withLock { kill() }
        }
    }

    private fun kill() {
        runCatching { writer?.close() }
        proc?.destroy()
        proc = null
        writer = null
        lines = null
    }

    /** blok bez równoległego rozpakowywania (np. update silnika) */
    suspend fun <T> exclusive(block: () -> T): T = prepareLock.withLock { block() }

    /** stop procesu, np. przed update */
    suspend fun shutdown() {
        idleJob?.cancel()
        workerLock.withLock { kill() }
    }
}
