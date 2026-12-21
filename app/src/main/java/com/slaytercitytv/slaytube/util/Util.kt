package com.slaytercitytv.slaytube.util

import com.slaytercitytv.slaytube.sites.Sites
import android.net.Uri
import androidx.core.net.toUri
import com.slaytercitytv.slaytube.R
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
        h <= 0 -> L.s(R.string.quality_best)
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
    // link bez https://, np. youtu.be/xyz albo cda.pl/video/123
    private val bareDomain = Regex("""^([\w-]+\.)+[a-z]{2,}/\S*""", RegexOption.IGNORE_CASE)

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

    private fun uri(url: String): Uri? = runCatching { url.toUri() }.getOrNull()

    /** strona filmu do pobrania (przycisk w przeglądarce) */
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

    /** playlisty i kanały YT, pobierane jako lista (inne strony rozpoznaje silnik) */
    fun isCollection(url: String): Boolean {
        if (!Sites.isYouTube(url)) return false
        val u = uri(url) ?: return false
        val path = u.path ?: ""
        if (path.startsWith("/playlist")) return true
        if (path.startsWith("/@") || path.startsWith("/channel/") || path.startsWith("/c/") || path.startsWith("/user/")) return true
        val hasList = u.getQueryParameterSafe("list") != null
        val hasVideo = u.getQueryParameterSafe("v") != null || (u.host ?: "").contains("youtu.be") || path.startsWith("/shorts/")
        return hasList && !hasVideo
    }

    fun isChannel(url: String): Boolean {
        if (!Sites.isYouTube(url)) return false
        val path = uri(url)?.path ?: return false
        return path.startsWith("/@") || path.startsWith("/channel/") || path.startsWith("/c/") || path.startsWith("/user/")
    }

    fun hasPlaylist(url: String): Boolean = uri(url)?.getQueryParameterSafe("list") != null

    private fun Uri.getQueryParameterSafe(name: String): String? =
        runCatching { getQueryParameter(name) }.getOrNull()?.takeIf { it.isNotBlank() }
}

/** czytelny komunikat z wyjątku yt-dlp */
/** url opcjonalnie, żeby 403 z YouTube nie dostało komunikatu o blokadzie strony */
fun cleanError(e: Throwable, url: String? = null): String {
    if (e is com.slaytercitytv.slaytube.data.CdaPremium.SessionExpired) return e.message ?: L.s(R.string.err_cda_session)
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
        // połączenie odrzucone na telefonie albo w sieci: proxy, VPN, bloker reklam, prywatny DNS
        msg.contains("Connection refused", true) || msg.contains("Errno 111", true) -> L.s(R.string.err_refused)
        msg.contains("Requested format is not available", true) -> L.s(R.string.err_format)
        // inne strony
        msg.contains("Unsupported URL", true) -> L.s(R.string.err_unsupported)
        msg.contains("DRM", false) -> L.s(R.string.err_drm)
        isGeoBlock(msg) -> L.s(R.string.err_geo)
        msg.contains("premium", true) || msg.contains("subscription", true) -> L.s(R.string.err_premium)
        msg.contains("login", true) || msg.contains("log in", true) || msg.contains("sign in", true) ||
            msg.contains("--cookies", true) || msg.contains("account", true) -> L.s(R.string.err_login)
        msg.contains("No video formats found", true) || msg.contains("No media found", true) -> L.s(R.string.err_no_media)
        msg.contains("HTTP Error 403", true) && !com.slaytercitytv.slaytube.sites.Sites.isYouTube(url) -> L.s(R.string.err_blocked)
        msg.contains("HTTP Error 404", true) || msg.contains("HTTP Error 410", true) -> L.s(R.string.err_gone)
        else -> hideEngineNames(msg).take(400)
    }
}

// GeoRestrictedError i to, co strony same zwracają o blokadzie regionalnej
private val geoPatterns = listOf(
    "geo restrict", "geo-restrict", "georestrict", "geo restriction", "geoblock", "geo-block", "geo block",
    "geoip", "geo ip", "geo-ip", "geolocation", "geo-fenc", "geofenc",
    "not available in your country", "not available from your location", "from your location",
    "in your region", "in your country", "your country", "available only in",
    "only available in", "not available in this region", "region lock",
)

private fun isGeoBlock(text: String): Boolean = geoPatterns.any { text.contains(it, true) }

/** komunikaty silnika bez nazw narzędzi i linków do ich docsów */
private fun hideEngineNames(text: String): String = text
    .replace(Regex("""(?i)\s*(see|refer to|check)?\s*https?://\S*(yt-dlp|youtube-dl|ffmpeg)\S*"""), "")
    .replace(Regex("""(?i)\s*(Use|Run|Try)\s+--[\w-]+[^.]*\.?"""), "")
    .replace(Regex("""(?i)\byt-?dlp\b|\byoutube-?dl[\w-]*"""), L.s(R.string.engine_word))
    .replace(Regex("""(?i)\bff(mpeg|probe)\b"""), L.s(R.string.conv_module))
    .replace(Regex("""(?i)\bpython\d*(\.\d+)*\b"""), L.s(R.string.engine_word))
    .trim()
