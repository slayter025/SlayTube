package com.slaytercitytv.slaytube.transfer

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.os.Build
import androidx.core.net.toUri
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.DownloadKind
import com.slaytercitytv.slaytube.data.DownloadSpec
import com.slaytercitytv.slaytube.data.DownloadStore
import com.slaytercitytv.slaytube.data.DownloadTask
import com.slaytercitytv.slaytube.data.SavedFile
import com.slaytercitytv.slaytube.data.TaskStatus
import com.slaytercitytv.slaytube.download.MediaSaver
import com.slaytercitytv.slaytube.util.L
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import android.provider.OpenableColumns
import android.util.Log
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import com.slaytercitytv.slaytube.data.Settings
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Przesyłanie przez Wi-Fi: strona w sieci lokalnej, działa tylko przy otwartym ekranie i z kodem */
object TransferServer {
    data class State(
        val running: Boolean = false,
        val starting: Boolean = false,
        /** adres IP z portem, zawsze działa */
        val address: String? = null,
        /** nazwa.local z portem, null gdy ogłaszanie nazwy się nie udało */
        val host: String? = null,
        val nameConflict: Boolean = false,
        /** port wybrany w ustawieniach jest zajęty przez inną aplikację */
        val portBusy: Int? = null,
        /** telefon udostępnia własny hotspot, a nie jest w sieci Wi-Fi */
        val hotspot: Boolean = false,
        /** Wi-Fi bez hasła (kawiarnia, hotel), inni w tej sieci mogą podejrzeć ruch */
        val openNetwork: Boolean = false,
        val pin: String = "",
        val clients: Set<String> = emptySet(),
        val sent: Int = 0,
        val received: Int = 0,
        /** nazwa pliku, który właśnie idzie, i postęp 0..1 (-1 = nieznany) */
        val current: String? = null,
        val progress: Float = -1f,
        val noWifi: Boolean = false,
        /** ostatni błąd przesyłania, widoczny na ekranie telefonu (do zgłoszeń) */
        val lastError: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var server: ServerSocket? = null
    private var pool: ExecutorService? = null
    /** token sesji -> ostatnie użycie; sesja bez ruchu wygasa */
    private val tokens = mutableMapOf<String, Long>()
    private const val SESSION_IDLE = 15 * 60_000L
    private var wrongPins = 0
    private lateinit var app: Context
    private val random = SecureRandom()

    private const val PORT = 8080
    private const val TAG = "SlayTransfer"

    private var mdns: MdnsResponder? = null

    /** start w tle, bo ogłaszanie nazwy w sieci nie może iść w wątku UI */
    fun start(context: Context) {
        app = context.applicationContext
        synchronized(this) {
            if (server != null || _state.value.starting) return
            _state.value = State(starting = true)
        }
        Thread({ startBlocking() }, "slaytube-transfer").start()
    }

    private fun startBlocking() {
        val (ip, hotspot, open) = localAddress(app) ?: run {
            _state.value = State(noWifi = true)
            return
        }
        val port = Settings.current.transferPort
        val socket = runCatching {
            ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(port)) }
        }.getOrElse {
            _state.value = State(portBusy = port)
            return
        }
        synchronized(this) {
            if (!_state.value.starting) { runCatching { socket.close() }; return } // zamknięto ekran w trakcie startu
            server = socket
        }
        tokens.clear()
        wrongPins = 0
        val name = Settings.current.transferName
        val responder = MdnsResponder(app, name, ip)
        val mdnsOk = responder.start()
        mdns = responder
        val exec = Executors.newCachedThreadPool()
        pool = exec
        _state.value = State(
            running = true,
            address = "${ip.hostAddress}:$port",
            host = if (mdnsOk && !responder.conflict) "$name.local:$port" else null,
            nameConflict = responder.conflict,
            hotspot = hotspot,
            openNetwork = open,
            pin = newPin(),
        )
        exec.execute {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                exec.execute {
                    runCatching { handle(client) }.onFailure { Log.w(TAG, "connection failed", it) }
                    // najpierw koniec wysyłania, potem zamknięcie, inaczej końcówka pliku może się urwać
                    runCatching { client.shutdownOutput() }
                    runCatching { client.close() }
                }
            }
        }
    }

    @Synchronized
    fun stop() {
        runCatching { server?.close() }
        server = null
        mdns?.stop()
        mdns = null
        pool?.shutdownNow()
        pool = null
        tokens.clear()
        _state.value = State()
    }

    private fun newPin() = (100_000 + random.nextInt(900_000)).toString()

    private data class Local(val ip: Inet4Address, val hotspot: Boolean, val open: Boolean)

    /** adres telefonu w sieci Wi-Fi, a bez niej adres własnego hotspota */
    private fun localAddress(context: Context): Local? {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val net = cm.allNetworks.firstOrNull { n ->
            val caps = cm.getNetworkCapabilities(n)
            caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        }
        net?.let { n ->
            cm.getLinkProperties(n)?.linkAddresses?.map { it.address }
                ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                ?.let { return Local(it as Inet4Address, hotspot = false, open = isOpenWifi(cm.getNetworkCapabilities(n))) }
        }
        // hotspot nie jest siecią w ConnectivityManager, szukam go wśród interfejsów
        val skip = listOf("rmnet", "ccmni", "dummy", "tun", "ipsec", "lo", "v4-", "clat", "p2p")
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual && skip.none { p -> it.name.startsWith(p) } }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        }.getOrNull()?.let { Local(it as Inet4Address, hotspot = true, open = false) }
    }

    /** sieć bez hasła albo z logowaniem na stronie (hotspoty w kawiarniach, hotelach) */
    private fun isOpenWifi(caps: NetworkCapabilities?): Boolean {
        caps ?: return false
        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) return true
        if (Build.VERSION.SDK_INT < 31) return false
        val info = caps.transportInfo as? WifiInfo ?: return false
        return info.currentSecurityType == WifiInfo.SECURITY_TYPE_OPEN || info.currentSecurityType == WifiInfo.SECURITY_TYPE_OWE
    }

    // --- HTTP ---

    private class Request(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val body: InputStream,
        val from: String,
    ) {
        val token: String? get() = headers["cookie"]?.split(';')?.map { it.trim() }
            ?.firstOrNull { it.startsWith("st=") }?.removePrefix("st=")
    }

    private fun handle(socket: Socket) {
        socket.soTimeout = 60_000
        val input = socket.getInputStream().buffered(64 * 1024)
        val out = BufferedOutputStream(socket.getOutputStream(), 64 * 1024)
        val line = readLine(input) ?: return
        val parts = line.split(' ')
        if (parts.size < 2) return
        val headers = mutableMapOf<String, String>()
        while (true) {
            val h = readLine(input) ?: break
            if (h.isEmpty()) break
            val i = h.indexOf(':')
            if (i > 0) headers[h.substring(0, i).trim().lowercase()] = h.substring(i + 1).trim()
        }
        val target = parts[1]
        val path = target.substringBefore('?')
        val query = target.substringAfter('?', "").split('&').filter { it.contains('=') }.associate {
            URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }
        val req = Request(parts[0], path, query, headers, input, socket.inetAddress.hostAddress ?: "")
        route(req, out)
        out.flush()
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

    private fun route(req: Request, out: OutputStream) {
        val now = System.currentTimeMillis()
        val authed = req.token?.let { t ->
            synchronized(tokens) {
                tokens.entries.removeAll { now - it.value > SESSION_IDLE }
                if (t in tokens) { tokens[t] = now; true } else false
            }
        } == true
        when {
            req.method == "GET" && (req.path == "/" || req.path == "/index.html") -> page(out)
            req.method == "POST" && req.path == "/api/login" -> login(req, out)
            !authed -> json(out, 401, JSONObject().put("error", "auth"))
            req.method == "GET" && req.path == "/api/library" -> library(out)
            req.method == "GET" && req.path.startsWith("/file/") ->
                file(URLDecoder.decode(req.path.removePrefix("/file/"), "UTF-8"), req.query["inline"] == "1", out)
            req.method == "GET" && req.path.startsWith("/thumb/") -> thumb(req.path.removePrefix("/thumb/"), out)
            req.method == "GET" && req.path == "/zip" -> zip(req.query["ids"].orEmpty().split(',').filter { it.isNotBlank() }, out)
            req.method == "POST" && req.path == "/api/upload" -> upload(req, out)
            else -> json(out, 404, JSONObject().put("error", "not found"))
        }
        // długie przesyłanie pliku liczy się jako aktywność, sesja nie wygasa w trakcie
        if (authed) req.token?.let { t -> synchronized(tokens) { if (t in tokens) tokens[t] = System.currentTimeMillis() } }
    }

    private fun head(out: OutputStream, code: Int, type: String, length: Long? = null, extra: Map<String, String> = emptyMap()) {
        val status = when (code) { 200 -> "OK"; 401 -> "Unauthorized"; 404 -> "Not Found"; 413 -> "Payload Too Large"; 415 -> "Unsupported Media Type"; else -> "Error" }
        val sb = StringBuilder("HTTP/1.1 $code $status\r\nContent-Type: $type\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\n")
        length?.let { sb.append("Content-Length: $it\r\n") }
        extra.forEach { (k, v) -> sb.append("$k: $v\r\n") }
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(Charsets.UTF_8))
    }

    private fun json(out: OutputStream, code: Int, body: Any, extra: Map<String, String> = emptyMap()) {
        val bytes = body.toString().toByteArray(Charsets.UTF_8)
        head(out, code, "application/json; charset=utf-8", bytes.size.toLong(), extra)
        out.write(bytes)
    }

    private fun page(out: OutputStream) {
        val html = app.assets.open("transfer/index.html").bufferedReader().readText()
            .replace("/*STRINGS*/", strings().toString())
        val bytes = html.toByteArray(Charsets.UTF_8)
        head(out, 200, "text/html; charset=utf-8", bytes.size.toLong())
        out.write(bytes)
    }

    /** teksty strony w języku aplikacji */
    private fun strings(): JSONObject {
        val keys = mapOf(
            "pin_title" to R.string.wt_pin_title, "pin_sub" to R.string.wt_pin_sub, "pin_wrong" to R.string.wt_pin_wrong,
            "enter" to R.string.wt_enter, "library" to R.string.wt_library, "all" to R.string.wt_all,
            "videos" to R.string.lib_videos, "music" to R.string.wt_music, "covers" to R.string.wt_covers,
            "download" to R.string.wt_download, "zip" to R.string.wt_zip, "selected" to R.string.wt_selected,
            "empty" to R.string.wt_empty, "send_title" to R.string.wt_send_title, "send_sub" to R.string.wt_send_sub,
            "choose" to R.string.wt_choose, "sent_ok" to R.string.wt_sent_ok, "sent_fail" to R.string.wt_sent_fail,
            "unsupported" to R.string.wt_unsupported, "lost" to R.string.wt_lost, "from_phone" to R.string.wt_from_phone,
            "hint_title" to R.string.wt_hint_title, "hint_text" to R.string.wt_hint_text, "hint_ok" to R.string.wt_hint_ok,
            "hint_ip" to R.string.wt_hint_ip,
            "select_all" to R.string.rc_select_all, "select_none" to R.string.rc_select_none, "count" to R.string.wt_count,
        )
        return JSONObject().apply { keys.forEach { (k, r) -> put(k, L.s(r)) } }
    }

    private fun login(req: Request, out: OutputStream) {
        val body = readBody(req, 1024)
        val pin = runCatching { JSONObject(body).optString("pin") }.getOrDefault("")
        if (pin == _state.value.pin) {
            val token = ByteArray(16).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
            synchronized(tokens) { tokens[token] = System.currentTimeMillis() }
            _state.update { it.copy(clients = it.clients + req.from) }
            json(out, 200, JSONObject().put("ok", true), mapOf("Set-Cookie" to "st=$token; Path=/; HttpOnly; SameSite=Strict"))
        } else {
            // za dużo prób: nowy kod na telefonie
            if (++wrongPins >= 8) { wrongPins = 0; _state.update { it.copy(pin = newPin()) } }
            json(out, 401, JSONObject().put("ok", false))
        }
    }

    private fun readBody(req: Request, max: Int): String {
        val len = req.headers["content-length"]?.toIntOrNull()?.coerceAtMost(max) ?: 0
        val buf = ByteArray(len)
        var read = 0
        while (read < len) { val n = req.body.read(buf, read, len - read); if (n < 0) break; read += n }
        return String(buf, 0, read, Charsets.UTF_8)
    }

    private fun doneFiles(): List<Pair<DownloadTask, Pair<Int, SavedFile>>> =
        DownloadStore.tasks.value.filter { it.status == TaskStatus.DONE }
            .flatMap { t -> t.outputs.mapIndexed { i, f -> t to (i to f) } }

    private fun fileId(t: DownloadTask, i: Int) = "${t.id}_$i"

    private fun library(out: OutputStream) {
        val arr = JSONArray()
        doneFiles().sortedByDescending { it.first.finishedAt }.forEach { (t, p) ->
            val (i, f) = p
            val kind = when {
                f.mime.startsWith("video") -> "video"
                f.mime.startsWith("audio") -> "audio"
                f.mime.startsWith("image") -> "image"
                else -> "other"
            }
            arr.put(
                JSONObject()
                    .put("id", fileId(t, i))
                    .put("title", if (t.outputs.size > 1) f.name.substringBeforeLast('.') else t.title)
                    .put("name", f.name)
                    .put("kind", kind)
                    .put("size", f.size)
                    .put("label", t.spec.label())
                    .put("uploader", t.uploader ?: "")
                    .put("thumb", thumbFor(t, i, kind))
                    .put("date", t.finishedAt)
                    // dla drugiego telefonu ze SlayTube, żeby odtworzyć wpis w bibliotece
                    .put("mime", f.mime)
                    .put("url", t.url)
                    .put("artist", t.artist ?: "")
                    .put("album", t.album ?: "")
                    .put("channelUrl", t.channelUrl ?: "")
                    .put("duration", if (t.outputs.size == 1) t.duration ?: 0L else 0L)
                    .put("spec", t.spec.toJson())
            )
        }
        json(out, 200, arr)
    }

    /** adres miniatury dla strony: z internetu, nasz plik okładki albo sam obraz */
    private fun thumbFor(t: DownloadTask, i: Int, kind: String): String = when {
        kind == "image" -> "/file/${fileId(t, i)}?inline=1"
        t.thumbnail?.startsWith("http") == true -> t.thumbnail
        Covers.localFile(app, t.thumbnail) != null -> "/thumb/${t.id}"
        else -> ""
    }

    private fun thumb(taskId: String, out: OutputStream) {
        val f = Covers.localFile(app, DownloadStore.get(taskId)?.thumbnail)
            ?: return json(out, 404, JSONObject().put("error", "not found"))
        head(out, 200, "image/jpeg", f.length())
        f.inputStream().use { it.copyTo(out) }
    }

    private fun findFile(id: String): SavedFile? = doneFiles().firstOrNull { fileId(it.first, it.second.first) == id }?.second?.second

    private fun disposition(name: String, inline: Boolean): String {
        val ascii = name.map { if (it.code in 32..126 && it != '"' && it != '\\') it else '_' }.joinToString("")
        return (if (inline) "inline" else "attachment") + "; filename=\"$ascii\"; filename*=UTF-8''" +
            URLEncoder.encode(name, "UTF-8").replace("+", "%20")
    }

    /** prawdziwy rozmiar pliku z systemu, zapisany w bibliotece mógł się zdezaktualizować */
    private fun realSize(f: SavedFile): Long? = runCatching {
        app.contentResolver.query(f.uri.toUri(), arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
    }.getOrNull()?.takeIf { it > 0 }

    private fun fail(what: String, e: Throwable) {
        Log.e(TAG, what, e)
        val msg = if (e is SecurityException) L.s(R.string.tr_err_access, what)
        else "$what: ${e.javaClass.simpleName} ${e.message ?: ""}".trim()
        _state.update { it.copy(current = null, progress = -1f, lastError = msg) }
    }

    private fun file(id: String, inline: Boolean, out: OutputStream) {
        val f = findFile(id) ?: return json(out, 404, JSONObject().put("error", "not found"))
        val stream = try {
            app.contentResolver.openInputStream(f.uri.toUri()) ?: throw java.io.FileNotFoundException(f.uri)
        } catch (e: Exception) {
            fail(f.name, e)
            return json(out, 404, JSONObject().put("error", e.message ?: "gone"))
        }
        val size = realSize(f)
        if (!inline) _state.update { it.copy(current = f.name, progress = 0f) }
        try {
            stream.use { input ->
                head(out, 200, f.mime, size, mapOf("Content-Disposition" to disposition(f.name, inline)))
                copy(input, out, size ?: f.size, report = !inline)
                out.flush()
            }
            if (!inline) _state.update { it.copy(sent = it.sent + 1, current = null, progress = -1f, lastError = null) }
        } catch (e: Exception) {
            if (!inline) fail(f.name, e)
        }
    }

    private fun zip(ids: List<String>, out: OutputStream) {
        val files = ids.mapNotNull { findFile(it) }
        if (files.isEmpty()) return json(out, 404, JSONObject().put("error", "empty"))
        head(out, 200, "application/zip", null, mapOf("Content-Disposition" to disposition("SlayTube.zip", false)))
        val used = mutableSetOf<String>()
        ZipOutputStream(out).apply { setLevel(Deflater.NO_COMPRESSION) }.use { zip ->
            files.forEach { f ->
                var name = f.name
                var n = 2
                while (!used.add(name)) name = f.name.substringBeforeLast('.') + " ($n)." + f.name.substringAfterLast('.').also { n++ }
                _state.update { it.copy(current = name, progress = 0f) }
                runCatching { app.contentResolver.openInputStream(f.uri.toUri()) }
                    .onFailure { fail(name, it) }.getOrNull()?.use { input ->
                    zip.putNextEntry(ZipEntry(name))
                    copy(input, zip, f.size, report = true)
                    zip.closeEntry()
                }
                _state.update { it.copy(sent = it.sent + 1) }
            }
        }
        _state.update { it.copy(current = null, progress = -1f) }
    }

    private fun upload(req: Request, out: OutputStream) {
        val name = File(req.query["name"].orEmpty()).name.trim().take(180)
        val length = req.headers["content-length"]?.toLongOrNull() ?: -1L
        val kind = MediaSaver.kindOf(name)
        if (name.isEmpty() || kind == null) return json(out, 415, JSONObject().put("error", L.s(R.string.wt_unsupported)))
        if (length <= 0) return json(out, 413, JSONObject().put("error", "length"))
        val dir = File(app.cacheDir, "transfer").apply { mkdirs() }
        val tmp = File(dir, name)
        try {
            _state.update { it.copy(current = name, progress = 0f) }
            tmp.outputStream().buffered(256 * 1024).use { copy(req.body, it, length, report = true, limit = length) }
            if (tmp.length() != length) throw IllegalStateException("incomplete")
            val saved = MediaSaver.save(app, tmp)
            val now = System.currentTimeMillis()
            val id = UUID.randomUUID().toString()
            val meta = Covers.read(app, saved, id)
            // plik z komputera trafia do biblioteki jak zwykłe pobranie
            DownloadStore.add(
                DownloadTask(
                    id = id,
                    url = "",
                    title = meta.title ?: name.substringBeforeLast('.'),
                    thumbnail = meta.cover,
                    uploader = L.s(R.string.wt_from_pc),
                    artist = meta.artist,
                    album = meta.album,
                    duration = meta.duration,
                    spec = DownloadSpec(kind),
                    status = TaskStatus.DONE,
                    progress = 1f,
                    createdAt = now,
                    finishedAt = now,
                    outputs = listOf(saved),
                )
            )
            _state.update { it.copy(received = it.received + 1, current = null, progress = -1f) }
            json(out, 200, JSONObject().put("ok", true))
        } catch (e: Exception) {
            _state.update { it.copy(current = null, progress = -1f) }
            runCatching { json(out, 500, JSONObject().put("error", L.s(R.string.wt_sent_fail))) }
        } finally {
            tmp.delete()
        }
    }

    private fun copy(input: InputStream, out: OutputStream, total: Long, report: Boolean, limit: Long = Long.MAX_VALUE) {
        val buf = ByteArray(256 * 1024)
        var done = 0L
        var lastReport = 0L
        while (done < limit) {
            val n = input.read(buf, 0, minOf(buf.size.toLong(), limit - done).toInt())
            if (n < 0) break
            out.write(buf, 0, n)
            done += n
            if (report && total > 0 && done - lastReport > 2 * 1024 * 1024) {
                lastReport = done
                _state.update { it.copy(progress = (done.toFloat() / total).coerceIn(0f, 1f)) }
            }
        }
    }
}
