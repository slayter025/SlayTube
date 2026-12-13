package com.slaytercitytv.slaytube.sites

import androidx.core.net.toUri

/**
 * Źródła filmów. YouTube ma pełne wsparcie (szukanie, kanały, szybki podgląd),
 * reszta stron idzie ogólną ścieżką silnika.
 */
object Sites {

    private fun host(url: String?): String? =
        url?.let { runCatching { it.toUri().host }.getOrNull() }?.lowercase()?.removePrefix("www.")?.removePrefix("m.")

    fun isYouTube(url: String?): Boolean {
        val h = host(url) ?: return false
        return h == "youtube.com" || h.endsWith(".youtube.com") || h == "youtu.be" || h == "youtube-nocookie.com"
    }

    // ładne nazwy popularnych stron, reszta pokazuje się jako domena
    private val names = listOf(
        "music.youtube.com" to "YouTube Music",
        "youtube.com" to "YouTube",
        "youtu.be" to "YouTube",
        "cda.pl" to "CDA",
        "tvp.pl" to "TVP",
        "vimeo.com" to "Vimeo",
        "soundcloud.com" to "SoundCloud",
        "dailymotion.com" to "Dailymotion",
        "twitch.tv" to "Twitch",
        "tiktok.com" to "TikTok",
        "x.com" to "X",
        "twitter.com" to "X",
        "facebook.com" to "Facebook",
        "fb.watch" to "Facebook",
        "instagram.com" to "Instagram",
        "reddit.com" to "Reddit",
        "bandcamp.com" to "Bandcamp",
        "mixcloud.com" to "Mixcloud",
        "bilibili.com" to "Bilibili",
    )

    /** krótka nazwa źródła: YouTube, CDA, TVP albo po prostu domena */
    fun label(url: String?): String? {
        val h = host(url) ?: return null
        return names.firstOrNull { (d, _) -> h == d || h.endsWith(".$d") }?.second ?: h
    }

    /** nazwa źródła do pokazania obok filmu, dla YouTube null (to domyślne źródło) */
    fun badge(url: String?): String? = if (isYouTube(url)) null else label(url)

    /** popularne serwisy do okna "Skąd mogę pobierać" */
    val popular = listOf(
        "CDA", "TVP VOD", "Vimeo", "SoundCloud", "Dailymotion",
        "Twitch", "TikTok", "X", "Facebook", "Instagram", "Reddit", "Bandcamp", "Mixcloud",
    )
}
