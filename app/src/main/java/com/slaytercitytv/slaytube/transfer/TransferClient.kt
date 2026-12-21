package com.slaytercitytv.slaytube.transfer

import android.content.Context
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.DownloadSpec
import com.slaytercitytv.slaytube.data.DownloadStore
import com.slaytercitytv.slaytube.data.DownloadTask
import com.slaytercitytv.slaytube.data.TaskStatus
import com.slaytercitytv.slaytube.download.MediaSaver
import com.slaytercitytv.slaytube.util.L
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

/**
 * Odbieranie plików z drugiego telefonu ze SlayTube (jego TransferServer).
 * Własny klient HTTP na gniazdach, bo aplikacja ma wyłączony ruch bez szyfrowania dla HttpURLConnection.
 */
object TransferClient {
    data class Item(
        val id: String,
        val title: String,
        val name: String,
        val kind: String,
        val size: Long,
        val label: String,
        val uploader: String,
        val thumb: String,
        val mime: String,
        val url: String,
        val artist: String,
        val album: String,
        val channelUrl: String,
        val duration: Long,
        val spec: DownloadSpec,
        /** taki plik już jest w bibliotece */
        val have: Boolean,
    )

    enum class Phase { IDLE, CONNECTING, LIST, RECEIVING, DONE }

    data class State(
        val phase: Phase = Phase.IDLE,
        val address: String = "",
        val items: List<Item> = emptyList(),
        val current: String? = null,
        val progress: Float = -1f,
        val index: Int = 0,
        val total: Int = 0,
        val received: Int = 0,
        val failed: Int = 0,
        val error: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var active: Socket? = null
    private var host = ""
    private var port = 0
    private var cookie: String? = null

    /** adres i kod z kodu QR albo z wpisanego tekstu: "http://192.168.1.20:8080/#pin=1234" */
    fun parse(text: String): Pair<String, String?>? {
        val t = text.trim().removePrefix("http://").removePrefix("https://")
        val pin = Regex("pin=(\\d{4})").find(t)?.groupValues?.get(1)
        val addr = t.substringBefore('/').substringBefore('#').substringBefore('?')
        val h = addr.substringBeforeLast(':', "")
        val p = addr.substringAfterLast(':', "").toIntOrNull()
        if (h.isBlank() || p == null || p !in 1..65535) return null
        return addr to pin
    }

    fun connect(address: String, pin: String) {
        val parsed = parse(address) ?: run {
            _state.value = State(address = address, error = L.s(R.string.rc_err_address))
            return
        }
        job?.cancel()
        _state.value = State(phase = Phase.CONNECTING, address = parsed.first)
        job = scope.launch {
            host = parsed.first.substringBeforeLast(':')
            port = parsed.first.substringAfterLast(':').toInt()
            cookie = null
            try {
                val body = JSONObject().put("pin", pin).toString().toByteArray()
                call("POST", "/api/login", body).use { r ->
                    if (r.code == 401) throw PinException()
                    if (r.code != 200) throw IOException("HTTP ${r.code}")
                    cookie = r.headers["set-cookie"]?.split(';')?.firstOrNull { it.trim().startsWith("st=") }?.trim()?.removePrefix("st=")
                }
                val items = library()
                _state.update { it.copy(phase = Phase.LIST, items = items, error = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: PinException) {
                _state.update { it.copy(phase = Phase.IDLE, error = L.s(R.string.rc_err_pin)) }
            } catch (e: Exception) {
                _state.update { it.copy(phase = Phase.IDLE, error = L.s(R.string.rc_err_connect)) }
            }
        }
    }

    /** po pobraniu wraca do listy z odświeżonymi oznaczeniami "masz już" */
    fun backToList() {
        job?.cancel()
        job = scope.launch {
            val items = runCatching { library() }.getOrNull()
            if (items == null) _state.value = State(error = L.s(R.string.rc_err_lost))
            else _state.update { it.copy(phase = Phase.LIST, items = items, error = null) }
        }
    }

    fun receive(context: Context, ids: Set<String>) {
        val app = context.applicationContext
        val list = _state.value.items.filter { it.id in ids }
        if (list.isEmpty()) return
        job?.cancel()
        _state.update { it.copy(phase = Phase.RECEIVING, total = list.size, index = 0, received = 0, failed = 0, error = null) }
        job = scope.launch {
            list.forEachIndexed { n, item ->
                ensureActive()
                _state.update { it.copy(index = n + 1, current = item.title, progress = 0f) }
                try {
                    receiveOne(app, item)
                    _state.update { it.copy(received = it.received + 1) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(failed = it.failed + 1) }
                }
            }
            _state.update { it.copy(phase = Phase.DONE, current = null, progress = -1f) }
        }
    }

    /** przerwanie pobierania: zamknięcie gniazda odblokowuje czekający odczyt */
    fun cancel() {
        job?.cancel()
        runCatching { active?.close() }
        val s = _state.value
        if (s.phase == Phase.RECEIVING) _state.value = s.copy(phase = Phase.DONE, current = null, progress = -1f)
    }

    fun reset() {
        job?.cancel()
        runCatching { active?.close() }
        cookie = null
        thumbs.clear()
        _state.value = State()
    }

    private fun library(): List<Item> {
        val arr = call("GET", "/api/library").use { r ->
            if (r.code != 200) throw IOException("HTTP ${r.code}")
            JSONArray(r.body.readBytes().toString(Charsets.UTF_8))
        }
        // pliki w bibliotece po nazwie i rozmiarze, żeby oznaczyć powtórki
        val mine = DownloadStore.tasks.value.filter { it.status == TaskStatus.DONE }
            .flatMap { it.outputs }.map { it.name to it.size }.toSet()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Item(
                id = o.optString("id"),
                title = o.optString("title"),
                name = o.optString("name"),
                kind = o.optString("kind"),
                size = o.optLong("size"),
                label = o.optString("label"),
                uploader = o.optString("uploader"),
                thumb = o.optString("thumb"),
                mime = o.optString("mime"),
                url = o.optString("url"),
                artist = o.optString("artist"),
                album = o.optString("album"),
                channelUrl = o.optString("channelUrl"),
                duration = o.optLong("duration"),
                spec = o.optJSONObject("spec")?.let { DownloadSpec.fromJson(it) } ?: DownloadSpec(MediaSaver.kindOf(o.optString("name")) ?: com.slaytercitytv.slaytube.data.DownloadKind.VIDEO),
                have = (o.optString("name") to o.optLong("size")) in mine,
            )
        }
    }

    private suspend fun receiveOne(context: Context, item: Item) {
        val dir = File(context.cacheDir, "receive").apply { mkdirs() }
        val tmp = File(dir, File(item.name).name.ifBlank { "file" })
        try {
            call("GET", "/file/${item.id}", track = true).use { r ->
                if (r.code != 200) throw IOException("HTTP ${r.code}")
                val total = r.length.takeIf { it > 0 } ?: item.size
                tmp.outputStream().buffered(256 * 1024).use { out ->
                    val buf = ByteArray(256 * 1024)
                    var done = 0L
                    var last = 0L
                    while (true) {
                        val n = r.body.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0 && done - last > 1024 * 1024) {
                            last = done
                            _state.update { it.copy(progress = (done.toFloat() / total).coerceIn(0f, 1f)) }
                        }
                    }
                }
                if (r.length > 0 && tmp.length() != r.length) throw IOException("incomplete")
            }
            val saved = MediaSaver.save(context, tmp)
            val id = UUID.randomUUID().toString()
            // okładka z drugiego telefonu, a gdy jej nie ma, z samego pliku
            val cover = when {
                item.kind == "image" -> saved.uri
                item.thumb.startsWith("http") -> item.thumb
                item.thumb.startsWith("/") -> thumb(item.thumb)?.let { Covers.save(context, id, it) }
                else -> null
            }
            val meta = if (cover == null) Covers.read(context, saved, id) else null
            val now = System.currentTimeMillis()
            DownloadStore.add(
                DownloadTask(
                    id = id,
                    url = item.url,
                    title = item.title.ifBlank { meta?.title ?: item.name.substringBeforeLast('.') },
                    thumbnail = cover ?: meta?.cover,
                    uploader = item.uploader.ifBlank { null },
                    duration = item.duration.takeIf { it > 0 } ?: meta?.duration,
                    spec = item.spec.copy(playlist = false),
                    status = TaskStatus.DONE,
                    progress = 1f,
                    createdAt = now,
                    finishedAt = now,
                    outputs = listOf(saved),
                    artist = item.artist.ifBlank { null } ?: meta?.artist,
                    album = item.album.ifBlank { null } ?: meta?.album,
                    channelUrl = item.channelUrl.ifBlank { null },
                )
            )
        } finally {
            tmp.delete()
        }
    }

    // miniatury listy: kilka naraz, zapamiętane do rozłączenia
    private val thumbs = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    private val thumbLimit = Semaphore(4)

    suspend fun thumb(path: String): ByteArray? {
        thumbs[path]?.let { return it }
        return withContext(Dispatchers.IO) {
            thumbLimit.withPermit {
                runCatching {
                    call("GET", path).use { r -> if (r.code == 200) r.body.readBytes() else null }
                }.getOrNull()
            }
        }?.also { if (thumbs.size < 300) thumbs[path] = it }
    }

    // --- HTTP ---

    private class PinException : Exception()

    private class Response(val code: Int, val headers: Map<String, String>, val body: InputStream, private val socket: Socket) : Closeable {
        val length: Long get() = headers["content-length"]?.toLongOrNull() ?: -1L
        override fun close() { runCatching { socket.close() } }
    }

    private fun call(method: String, path: String, body: ByteArray? = null, track: Boolean = false): Response {
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(host, port), 6_000)
            socket.soTimeout = 30_000
            if (track) active = socket
            val sb = StringBuilder("$method $path HTTP/1.1\r\nHost: $host:$port\r\nConnection: close\r\n")
            cookie?.let { sb.append("Cookie: st=$it\r\n") }
            if (body != null) sb.append("Content-Type: application/json\r\nContent-Length: ${body.size}\r\n")
            sb.append("\r\n")
            val out = socket.getOutputStream()
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
            body?.let { out.write(it) }
            out.flush()
            val input = socket.getInputStream().buffered(64 * 1024)
            val status = readLine(input) ?: throw IOException("no response")
            val code = status.split(' ').getOrNull(1)?.toIntOrNull() ?: throw IOException(status)
            val headers = mutableMapOf<String, String>()
            while (true) {
                val h = readLine(input) ?: break
                if (h.isEmpty()) break
                val i = h.indexOf(':')
                if (i > 0) headers[h.substring(0, i).trim().lowercase()] = h.substring(i + 1).trim()
            }
            return Response(code, headers, input, socket)
        } catch (e: Exception) {
            runCatching { socket.close() }
            throw e
        }
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
            if (sb.length > 16_384) return null
        }
    }
}
