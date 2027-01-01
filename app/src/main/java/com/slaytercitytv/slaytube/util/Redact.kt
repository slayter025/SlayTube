package com.slaytercitytv.slaytube.util

/** Maskowanie tokenów, nagłówków logowania i ścieżek w logach */
object Redact {
    // parametry linków, które bywają kluczem do sesji albo identyfikują urządzenie
    private val params = Regex(
        "(?i)([?&;](?:access_token|refresh_token|token|auth|authorization|key|api_key|sig|signature|lsig|" +
            "session|sessionid|sid|password|pass|pwd|hash|hmac|ip|ipbits|cookie|code)=)[^&\\s\"'<>]+"
    )
    private val bearer = Regex("(?i)(bearer\\s+)[A-Za-z0-9._~+/=-]{8,}")
    private val header = Regex("(?i)((?:cookie|set-cookie|authorization|x-auth-token)\\s*[:=]\\s*)[^\\r\\n]+")
    // długie ciągi szesnastkowe i base64 w JSON-ie pod nazwą tokenu
    private val jsonToken = Regex("(?i)(\"(?:access_token|refresh_token|token|password|cookie)\"\\s*:\\s*\")[^\"]+")
    private val appDir = Regex("/data/(?:user/\\d+|data)/com\\.slaytercitytv\\.slaytube[^\\s\"']*?(?=/|\\s|\"|'|$)")
    private val storage = Regex("/storage/emulated/\\d+")

    fun text(s: String?): String? = s?.let {
        it.replace(params, "$1***")
            .replace(bearer, "$1***")
            .replace(header, "$1***")
            .replace(jsonToken, "$1***")
            .replace(appDir, "<app>")
            .replace(storage, "<storage>")
    }

    /** nazwa pliku roboczego: tytuł jest potrzebny do diagnozy, ścieżka nie */
    fun fileName(name: String): String = name.substringAfterLast('/')
}
