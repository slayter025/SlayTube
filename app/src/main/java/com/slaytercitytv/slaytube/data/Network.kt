package com.slaytercitytv.slaytube.data

import com.slaytercitytv.slaytube.util.Vault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Ustawienia "Sieć i dostęp": proxy, kraj i konta w serwisach */
data class NetSettings(
    /** off / all / sites */
    val proxyMode: String = "off",
    val proxyUrl: String = "",
    /** domeny, dla których działa proxy w trybie "sites" */
    val proxySites: List<String> = listOf("tvp.pl"),
    /** "" = automatycznie, "never" = wyłączone, albo kod kraju (PL, ES...) */
    val country: String = "",
)

/** zapisane logowanie do serwisu (ciasteczka z wbudowanej przeglądarki) */
data class SiteAccount(val domain: String, val name: String, val savedAt: Long)

/** gotowe serwisy do logowania, żeby user nie musiał znać adresów */
data class LoginPreset(val name: String, val domain: String, val loginUrl: String)

object Network {
    private lateinit var prefs: SharedPreferences
    /** zaszyfrowane ciasteczka <domena>.enc */
    private lateinit var cookieDir: File
    /** odszyfrowane tylko na czas pracy silnika, potem z powrotem do .enc i kasowane */
    private lateinit var runDir: File
    private val vault = Vault("slaytube_cookies")
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sealJob: Job? = null
    private const val SEAL_AFTER = 10 * 60_000L

    private val _state = MutableStateFlow(NetSettings())
    val state: StateFlow<NetSettings> = _state.asStateFlow()
    val current: NetSettings get() = _state.value

    private val _accounts = MutableStateFlow<List<SiteAccount>>(emptyList())
    val accounts: StateFlow<List<SiteAccount>> = _accounts.asStateFlow()

    val presets = listOf(
        LoginPreset("TVP VOD", "tvp.pl", "https://vod.tvp.pl/"),
        LoginPreset("Vimeo", "vimeo.com", "https://vimeo.com/log_in"),
        LoginPreset("Instagram", "instagram.com", "https://www.instagram.com/accounts/login/"),
        LoginPreset("Facebook", "facebook.com", "https://m.facebook.com/login/"),
        LoginPreset("X", "x.com", "https://x.com/i/flow/login"),
        LoginPreset("TikTok", "tiktok.com", "https://www.tiktok.com/login"),
        LoginPreset("Twitch", "twitch.tv", "https://www.twitch.tv/login"),
    )

    val countries = listOf("PL", "ES", "DE", "GB", "FR", "IT", "US")

    fun init(context: Context) {
        prefs = context.getSharedPreferences("slaytube_network", Context.MODE_PRIVATE)
        cookieDir = File(context.noBackupFilesDir, "cookies").apply { mkdirs() }
        runDir = File(context.noBackupFilesDir, "cookies-run").apply { mkdirs() }
        // jawne pliki ze starych wersji i po ubitym procesie
        seal()
        cookieDir.listFiles { f -> f.name.endsWith(".txt") }?.forEach { f ->
            runCatching { File(cookieDir, f.nameWithoutExtension + ".enc").writeBytes(vault.encrypt(f.readBytes())) }
                .onSuccess { f.delete() }
        }
        val d = NetSettings()
        _state.value = NetSettings(
            proxyMode = prefs.getString("proxyMode", d.proxyMode)!!,
            proxyUrl = prefs.getString("proxyUrl", d.proxyUrl)!!,
            proxySites = prefs.getString("proxySites", null)?.let { splitDomains(it) } ?: d.proxySites,
            country = prefs.getString("country", d.country)!!,
        )
        _accounts.value = runCatching {
            val arr = JSONArray(prefs.getString("accounts", "[]"))
            List(arr.length()) {
                val o = arr.getJSONObject(it)
                SiteAccount(o.getString("domain"), o.getString("name"), o.optLong("savedAt"))
            }
        }.getOrDefault(emptyList()).filter { encFile(it.domain).isFile }
    }

    fun update(block: (NetSettings) -> NetSettings) {
        val s = block(_state.value)
        _state.value = s
        prefs.edit {
            putString("proxyMode", s.proxyMode)
            putString("proxyUrl", s.proxyUrl)
            putString("proxySites", s.proxySites.joinToString(","))
            putString("country", s.country)
        }
    }

    /** "tvp.pl, https://www.cda.pl/x" -> [tvp.pl, cda.pl] */
    fun splitDomains(text: String): List<String> =
        text.split(',', ' ', '\n', ';').mapNotNull { domainOf(it) }.distinct()

    /** sama domena bez www, z linku albo z wpisanej nazwy */
    fun domainOf(text: String): String? {
        val t = text.trim().lowercase()
        if (t.isEmpty()) return null
        val host = if (t.contains("://")) runCatching { t.toUri().host }.getOrNull() else t.substringBefore('/')
        return host?.removePrefix("www.")?.removePrefix("m.")?.takeIf { it.contains('.') }
    }

    private fun hostOf(url: String): String? =
        runCatching { url.toUri().host }.getOrNull()?.lowercase()

    private fun matches(host: String, domain: String) = host == domain || host.endsWith(".$domain")

    /** poprawny adres proxy? (http, https, socks4, socks5) */
    fun isValidProxy(url: String): Boolean =
        Regex("""^(https?|socks4a?|socks5h?)://[^\s/]+:\d{1,5}/?$""", RegexOption.IGNORE_CASE).matches(url.trim())

    // --- opcje dla silnika ---

    /** proxy dla danego linku albo null */
    fun proxyFor(url: String?): String? {
        val s = current
        if (s.proxyMode == "off" || !isValidProxy(s.proxyUrl)) return null
        if (s.proxyMode == "all") return s.proxyUrl.trim()
        val host = url?.let { hostOf(it) } ?: return null
        return s.proxyUrl.trim().takeIf { s.proxySites.any { d -> matches(host, d) } }
    }

    private fun encFile(domain: String) = File(cookieDir, "$domain.enc")

    /** ciasteczka dla linku, odszyfrowane na czas pracy silnika */
    @Synchronized
    fun cookiesFor(url: String?): File? {
        val host = url?.let { hostOf(it) } ?: return null
        val acc = _accounts.value.firstOrNull { matches(host, it.domain) } ?: return null
        val plain = File(runDir, "${acc.domain}.txt")
        if (!plain.isFile) {
            val enc = encFile(acc.domain).takeIf { it.isFile } ?: return null
            runCatching { plain.writeBytes(vault.decrypt(enc.readBytes())) }.getOrElse { return null }
        }
        scheduleSeal()
        return plain
    }

    /** szyfrowanie 10 min po ostatnim użyciu, gdy nic się nie pobiera */
    private fun scheduleSeal() {
        sealJob?.cancel()
        sealJob = io.launch {
            while (true) {
                delay(SEAL_AFTER)
                if (DownloadStore.tasks.value.none { it.status.isActive }) break
            }
            seal()
        }
    }

    /** szyfruje z powrotem, razem z ciasteczkami odświeżonymi przez silnik */
    @Synchronized
    fun seal() {
        if (!::runDir.isInitialized) return
        runDir.listFiles()?.forEach { f ->
            runCatching {
                if (f.length() > 0) File(cookieDir, f.nameWithoutExtension + ".enc").writeBytes(vault.encrypt(f.readBytes()))
            }
            f.delete()
        }
    }

    // --- konta ---

    /** ciasteczka z WebView w formacie Netscape; 0 = brak logowania */
    fun saveAccount(domain: String, name: String, extraUrl: String?): Int {
        val cm = CookieManager.getInstance()
        cm.flush()
        val urls = listOfNotNull("https://$domain/", "https://www.$domain/", "https://m.$domain/", extraUrl)
        val cookies = LinkedHashMap<String, String>()
        urls.forEach { u ->
            cm.getCookie(u)?.split(';')?.forEach { part ->
                val k = part.substringBefore('=').trim()
                val v = part.substringAfter('=', "").trim()
                if (k.isNotEmpty()) cookies[k] = v
            }
        }
        if (cookies.isEmpty()) return 0
        // WebView nie podaje daty wygaśnięcia, więc daję pół roku (serwis i tak sam unieważni sesję)
        val expiry = System.currentTimeMillis() / 1000 + 180L * 24 * 3600
        val text = buildString {
            appendLine("# Netscape HTTP Cookie File")
            cookies.forEach { (k, v) -> appendLine(".$domain\tTRUE\t/\tTRUE\t$expiry\t$k\t$v") }
        }
        encFile(domain).writeBytes(vault.encrypt(text.toByteArray()))
        File(runDir, "$domain.txt").delete()
        val list = _accounts.value.filterNot { it.domain == domain } +
            SiteAccount(domain, name, System.currentTimeMillis())
        saveAccounts(list)
        return cookies.size
    }

    fun removeAccount(domain: String) {
        encFile(domain).delete()
        File(runDir, "$domain.txt").delete()
        // wylogowanie też w przeglądarce, inaczej przy kolejnym zapisie wróciłoby stare logowanie
        val cm = CookieManager.getInstance()
        listOf("https://$domain/", "https://www.$domain/", "https://m.$domain/").forEach { u ->
            cm.getCookie(u)?.split(';')?.forEach { part ->
                val k = part.substringBefore('=').trim()
                if (k.isNotEmpty()) {
                    cm.setCookie(u, "$k=; Max-Age=0; Path=/")
                    cm.setCookie(u, "$k=; Max-Age=0; Path=/; Domain=.$domain")
                }
            }
        }
        cm.flush()
        saveAccounts(_accounts.value.filterNot { it.domain == domain })
    }

    private fun saveAccounts(list: List<SiteAccount>) {
        _accounts.value = list
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("domain", it.domain).put("name", it.name).put("savedAt", it.savedAt)) }
        prefs.edit { putString("accounts", arr.toString()) }
    }
}
