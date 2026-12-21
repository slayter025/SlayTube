package com.slaytercitytv.slaytube.transfer

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketTimeoutException

/**
 * Odpowiada w sieci lokalnej na pytania o "<nazwa>.local" adresem telefonu (mDNS, rekord A).
 * Tylko tyle, ile trzeba, żeby przeglądarka na komputerze znalazła telefon po nazwie.
 */
class MdnsResponder(context: Context, name: String, private val address: Inet4Address) {
    private val host = "${name.lowercase()}.local"
    private val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
    private var lock: WifiManager.MulticastLock? = null
    private var socket: MulticastSocket? = null
    private var thread: Thread? = null

    /** true, jeśli inne urządzenie w sieci już używa tej nazwy */
    @Volatile var conflict = false
        private set

    fun start(): Boolean = runCatching {
        lock = wifi.createMulticastLock("slaytube-mdns").apply { setReferenceCounted(false); acquire() }
        val iface = NetworkInterface.getByInetAddress(address)
        val s = MulticastSocket(null).apply {
            reuseAddress = true
            bind(InetSocketAddress(PORT))
            iface?.let { networkInterface = it }
            joinGroup(InetSocketAddress(GROUP, PORT), iface)
            timeToLive = 255
        }
        socket = s
        conflict = probe(s)
        if (!conflict) {
            // ogłoszenie przy starcie, żeby stare wpisy w pamięci komputerów od razu się odświeżyły
            repeat(2) { send(s, answer(0, null), InetSocketAddress(GROUP, PORT)); Thread.sleep(250) }
        }
        thread = Thread({ loop(s) }, "slaytube-mdns").apply { isDaemon = true; start() }
        true
    }.getOrElse {
        Log.w(TAG, "mDNS start failed", it)
        stop()
        false
    }

    fun stop() {
        runCatching { socket?.close() }
        socket = null
        thread = null
        runCatching { lock?.release() }
        lock = null
    }

    /** pyta o nazwę przed użyciem; odpowiedź z innego adresu = nazwa zajęta */
    private fun probe(s: MulticastSocket): Boolean {
        send(s, query(), InetSocketAddress(GROUP, PORT))
        val buf = ByteArray(1500)
        val end = System.currentTimeMillis() + 600
        s.soTimeout = 150
        while (System.currentTimeMillis() < end) {
            val p = DatagramPacket(buf, buf.size)
            try { s.receive(p) } catch (_: SocketTimeoutException) { continue }
            if (p.address == address) continue
            val answers = parseAnswersA(buf, p.length)
            if (answers.any { it.first.equals(host, true) && it.second != address }) return true
        }
        s.soTimeout = 0
        return false
    }

    private fun loop(s: MulticastSocket) {
        val buf = ByteArray(1500)
        while (!s.isClosed) {
            val p = DatagramPacket(buf, buf.size)
            try { s.receive(p) } catch (_: Exception) { if (s.isClosed) break else continue }
            runCatching { handle(s, buf, p) }
        }
    }

    private fun handle(s: MulticastSocket, buf: ByteArray, p: DatagramPacket) {
        val len = p.length
        if (len < 12) return
        val id = u16(buf, 0)
        val flags = u16(buf, 2)
        if (flags and 0x8000 != 0) return // odpowiedź, nie pytanie
        val qd = u16(buf, 4)
        var pos = 12
        repeat(qd) {
            val (qname, next) = readName(buf, pos, len) ?: return
            if (next + 4 > len) return
            val qtype = u16(buf, next)
            val qclass = u16(buf, next + 2)
            pos = next + 4
            if (qname.equals(host, true) && (qtype == TYPE_A || qtype == TYPE_ANY)) {
                // pytanie spoza portu 5353 albo z bitem QU: odpowiedź bezpośrednio do pytającego
                val legacy = p.port != PORT
                val unicast = legacy || qclass and 0x8000 != 0
                val target = if (unicast) InetSocketAddress(p.address, p.port) else InetSocketAddress(GROUP, PORT)
                send(s, answer(if (legacy) id else 0, if (legacy) qname else null), target)
                return
            }
        }
    }

    private fun send(s: MulticastSocket, data: ByteArray, to: InetSocketAddress) {
        runCatching { s.send(DatagramPacket(data, data.size, to)) }
    }

    private fun query(): ByteArray = ByteArrayOutputStream().apply {
        write16(0); write16(0); write16(1); write16(0); write16(0); write16(0)
        writeName(host); write16(TYPE_A); write16(CLASS_IN)
    }.toByteArray()

    /** echoQuestion != null przy starszych klientach, którzy oczekują powtórzenia pytania */
    private fun answer(id: Int, echoQuestion: String?): ByteArray = ByteArrayOutputStream().apply {
        write16(id); write16(0x8400)
        write16(if (echoQuestion != null) 1 else 0); write16(1); write16(0); write16(0)
        if (echoQuestion != null) { writeName(echoQuestion); write16(TYPE_A); write16(CLASS_IN) }
        writeName(host)
        write16(TYPE_A)
        write16(if (echoQuestion != null) CLASS_IN else CLASS_IN or 0x8000) // bit cache-flush
        write32(TTL)
        write16(4)
        write(address.address)
    }.toByteArray()

    private fun parseAnswersA(buf: ByteArray, len: Int): List<Pair<String, InetAddress>> {
        if (len < 12 || u16(buf, 2) and 0x8000 == 0) return emptyList()
        val qd = u16(buf, 4)
        val an = u16(buf, 6)
        var pos = 12
        repeat(qd) { val (_, n) = readName(buf, pos, len) ?: return emptyList(); pos = n + 4 }
        val out = mutableListOf<Pair<String, InetAddress>>()
        repeat(an) {
            val (name, n) = readName(buf, pos, len) ?: return out
            if (n + 10 > len) return out
            val type = u16(buf, n)
            val rdLen = u16(buf, n + 8)
            val data = n + 10
            if (type == TYPE_A && rdLen == 4 && data + 4 <= len) {
                out += name to InetAddress.getByAddress(buf.copyOfRange(data, data + 4))
            }
            pos = data + rdLen
        }
        return out
    }

    /** nazwa DNS z obsługą skrótów (wskaźników), zwraca nazwę i pozycję za nią */
    private fun readName(buf: ByteArray, start: Int, len: Int): Pair<String, Int>? {
        val parts = mutableListOf<String>()
        var pos = start
        var end = -1
        var jumps = 0
        while (pos < len) {
            val l = buf[pos].toInt() and 0xFF
            when {
                l == 0 -> { if (end < 0) end = pos + 1; return parts.joinToString(".") to end }
                l and 0xC0 == 0xC0 -> {
                    if (pos + 1 >= len || ++jumps > 10) return null
                    if (end < 0) end = pos + 2
                    pos = ((l and 0x3F) shl 8) or (buf[pos + 1].toInt() and 0xFF)
                }
                else -> {
                    if (pos + 1 + l > len) return null
                    parts += String(buf, pos + 1, l, Charsets.UTF_8)
                    pos += 1 + l
                }
            }
        }
        return null
    }

    private fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)
    private fun ByteArrayOutputStream.write16(v: Int) { write(v shr 8 and 0xFF); write(v and 0xFF) }
    private fun ByteArrayOutputStream.write32(v: Int) { write16(v ushr 16); write16(v and 0xFFFF) }
    private fun ByteArrayOutputStream.writeName(n: String) {
        n.split('.').filter { it.isNotEmpty() }.forEach { val b = it.toByteArray(); write(b.size); write(b) }
        write(0)
    }

    companion object {
        private const val TAG = "SlayMdns"
        private const val PORT = 5353
        private val GROUP: InetAddress = InetAddress.getByName("224.0.0.251")
        private const val TYPE_A = 1
        private const val TYPE_ANY = 255
        private const val CLASS_IN = 1
        private const val TTL = 120

        /** dozwolona nazwa: małe litery, cyfry i myślniki, 1-30 znaków, bez myślnika na końcach */
        fun isValidName(n: String) = Regex("^[a-z0-9]([a-z0-9-]{0,28}[a-z0-9])?$").matches(n)
    }
}
