package com.slaytercitytv.slaytube.util

import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.R
import android.net.Uri
import java.util.Locale

object Fmt {
    private fun dec(x: Double): String {
        val s = String.format(Locale.US, "%.1f", x).removeSuffix(".0")
        return if (L.language == "en") s else s.replace('.', ',')
    }

    fun duration(sec: Long?): String? {
        if (sec == null || sec <= 0) return null
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }

    fun eta(sec: Long): String = duration(sec) ?: "0:00"

    fun views(n: Long?): String? {
        n ?: return null
        val num = when {
            n >= 1_000_000_000 -> L.s(R.string.views_bn, dec(n / 1e9))
            n >= 1_000_000 -> L.s(R.string.views_m, dec(n / 1e6))
            n >= 1_000 -> L.s(R.string.views_k, dec(n / 1e3))
            else -> n.toString()
        }
        return L.s(R.string.views_fmt, num)
    }

    fun bytes(b: Long?): String? {
        if (b == null || b <= 0) return null
        return when {
            b >= 1L shl 30 -> "${dec(b / (1024.0 * 1024 * 1024))} GB"
            b >= 1L shl 20 -> "${dec(b / (1024.0 * 1024))} MB"
            b >= 1L shl 10 -> "${dec(b / 1024.0)} KB"
            else -> "$b B"
        }
    }

    fun quality(h: Int): String = when {
        h >= 4320 -> "8K"
        h >= 2160 -> "4K"
        h >= 1440 -> "1440p"
        else -> "${h}p"
    }

    fun qualityBadge(h: Int): String? = when {
        h >= 4320 -> "8K"
        h >= 2160 -> "UHD"
        h >= 1440 -> "QHD"
        h >= 1080 -> "FHD"
        h >= 720 -> "HD"
        else -> null
    }
}

object Links {
    private val urlRegex = Regex("""https?://[^\s"'<>]+""")
    private val bareDomain = Regex("""^(www\.|m\.|music\.)?(youtube\.com|youtu\.be)/""", RegexOption.IGNORE_CASE)

    fun extract(text: String): String? =
        urlRegex.find(text)?.value?.trimEnd('.', ',', ')', ']', '!')

    fun looksLikeUrl(s: String): Boolean {
        val t = s.trim()
        if (t.contains(' ')) return false
        return t.startsWith("http://", true) || t.startsWith("https://", true) || bareDomain.containsMatchIn(t)
    }

    fun normalize(s: String): String {
        val t = s.trim()
        extract(t)?.let { return it }
        return if (bareDomain.containsMatchIn(t)) "https://$t" else t
    }

    private fun uri(url: String): Uri? = runCatching { Uri.parse(url) }.getOrNull()

    /** Strona filmu, którą da się pobrać (do pokazania przycisku w przeglądarce). */
    fun isDownloadable(url: String?): Boolean {
        url ?: return false
        val u = uri(url) ?: return false
        val host = u.host ?: return false
        if (!host.contains("youtube.com") && !host.contains("youtu.be")) return false
        val path = u.path ?: ""
        return (path.startsWith("/watch") && u.getQueryParameterSafe("v") != null) ||
            path.startsWith("/shorts/") || path.startsWith("/live/") ||
            (host.contains("youtu.be") && path.length > 1) ||
            (path.startsWith("/playlist") && u.getQueryParameterSafe("list") != null)
    }

    /** Playlisty i kanały (pobierane jako lista). */
    fun isCollection(url: String): Boolean {
        val u = uri(url) ?: return false
        val path = u.path ?: ""
        if (path.startsWith("/playlist")) return true
        if (path.startsWith("/@") || path.startsWith("/channel/") || path.startsWith("/c/") || path.startsWith("/user/")) return true
        val hasList = u.getQueryParameterSafe("list") != null
        val hasVideo = u.getQueryParameterSafe("v") != null || (u.host ?: "").contains("youtu.be") || path.startsWith("/shorts/")
        return hasList && !hasVideo
    }

    fun isChannel(url: String): Boolean {
        val path = uri(url)?.path ?: return false
        return path.startsWith("/@") || path.startsWith("/channel/") || path.startsWith("/c/") || path.startsWith("/user/")
    }

    fun hasPlaylist(url: String): Boolean = uri(url)?.getQueryParameterSafe("list") != null

    private fun Uri.getQueryParameterSafe(name: String): String? =
        runCatching { getQueryParameter(name) }.getOrNull()?.takeIf { it.isNotBlank() }
}

/** Czytelny komunikat z wyjątku yt-dlp. */
fun cleanError(e: Throwable): String {
    val raw = (e.message ?: e.toString()).trim()
    val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val errLine = lines.lastOrNull { it.startsWith("ERROR:") } ?: lines.lastOrNull() ?: raw
    var msg = errLine.removePrefix("ERROR:").trim()
    msg = msg.replace(Regex("""^\[[^\]]+]\s*[\w-]{6,}:\s*"""), "")
    return when {
        msg.contains("Sign in to confirm", true) -> L.s(R.string.err_bot)
        msg.contains("Private video", true) -> L.s(R.string.err_private)
        msg.contains("Video unavailable", true) -> L.s(R.string.err_unavailable)
        msg.contains("Unable to resolve host", true) || msg.contains("Failed to resolve", true) ||
            msg.contains("Errno 7", true) -> L.s(R.string.err_offline)
        msg.contains("Requested format is not available", true) -> L.s(R.string.err_format)
        else -> hideEngineNames(msg).take(400)
    }
}

/** Komunikaty silnika bez nazw narzędzi i odnośników do ich dokumentacji. */
private fun hideEngineNames(text: String): String = text
    .replace(Regex("""(?i)\s*(see|refer to|check)?\s*https?://\S*(yt-dlp|youtube-dl|ffmpeg)\S*"""), "")
    .replace(Regex("""(?i)\s*(Use|Run|Try)\s+--[\w-]+[^.]*\.?"""), "")
    .replace(Regex("""(?i)\byt-?dlp\b|\byoutube-?dl[\w-]*"""), L.s(R.string.engine_word))
    .replace(Regex("""(?i)\bff(mpeg|probe)\b"""), L.s(R.string.conv_module))
    .replace(Regex("""(?i)\bpython\d*(\.\d+)*\b"""), L.s(R.string.engine_word))
    .trim()
