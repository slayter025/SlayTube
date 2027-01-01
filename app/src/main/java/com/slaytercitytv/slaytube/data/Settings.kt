package com.slaytercitytv.slaytube.data

import android.content.Context
import androidx.core.content.edit
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

data class AppSettings(
    val defaultKind: DownloadKind = DownloadKind.VIDEO,
    val defaultHeight: Int = 1080,
    val container: String = "mp4",
    val audioFormat: String = "mp3",
    val audioQuality: String = "320K",
    val preferH264: Boolean = true,
    val embedThumbnail: Boolean = true,
    val embedMetadata: Boolean = true,
    val embedChapters: Boolean = true,
    val subtitles: Boolean = false,
    val subLangs: String = "pl,en",
    val fragments: Int = 4,
    val concurrent: Int = 2,
    val autoUpdate: Boolean = true,
    /** przy nowej wersji silnika najpierw pytanie, zamiast aktualizacji od razu */
    val engineAsk: Boolean = false,
    /** raz na dobę sprawdzanie nowej wersji aplikacji na GitHubie */
    val appAutoCheck: Boolean = true,
    val nightly: Boolean = false,
    val playerClient: String = "",
    val fastAnalysis: Boolean = true,
    val lightAnalysis: Boolean = true,
    val fastClip: Boolean = false,
    /** gdzie szuka pole wyszukiwania: youtube / soundcloud */
    val searchSource: String = "youtube",
    val language: String = "",
    /** ekran nie gaśnie, dopóki aplikacja jest na wierzchu */
    val keepScreenOn: Boolean = false,
    val pip: Boolean = true,
    val backgroundPlay: Boolean = true,
    /** film z przeglądarki gra dalej w małym oknie po wyjściu z aplikacji */
    val browserPip: Boolean = false,
    /** film z przeglądarki gra w tle jako sam dźwięk */
    val browserAudio: Boolean = false,
    val wifiOnly: Boolean = false,
    val scheduleCharging: Boolean = false,
    val scheduleNight: Boolean = true,
    val subsIntervalHours: Int = 6,
    val subsNotify: Boolean = true,
    val navStyle: String = "bottom",
    /** styl animacji dolnego paska: notch / wave / pill / line */
    val navAnim: String = "notch",
    val navAnimEnabled: Boolean = true,
    val introAnim: Boolean = true,
    /** przesyłanie przez Wi-Fi: nazwa w sieci (bez .local) i port */
    val transferName: String = "slaytube",
    val transferPort: Int = 8080,
    val theme: String = "dark",
)

object Settings {
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(AppSettings())
    val state: StateFlow<AppSettings> = _state.asStateFlow()
    val current: AppSettings get() = _state.value

    private val _history = MutableStateFlow<List<String>>(emptyList())
    val searchHistory: StateFlow<List<String>> = _history.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("slaytube_settings", Context.MODE_PRIVATE)
        _state.value = read()
        _history.value = runCatching {
            val arr = JSONArray(prefs.getString("history", "[]"))
            List(arr.length()) { arr.getString(it) }
        }.getOrDefault(emptyList())
    }

    private fun read(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            defaultKind = runCatching { DownloadKind.valueOf(prefs.getString("kind", d.defaultKind.name)!!) }
                .getOrDefault(d.defaultKind),
            defaultHeight = prefs.getInt("height", d.defaultHeight),
            container = prefs.getString("container", d.container)!!,
            audioFormat = prefs.getString("audioFormat", d.audioFormat)!!,
            audioQuality = prefs.getString("audioQuality", d.audioQuality)!!,
            preferH264 = prefs.getBoolean("h264", d.preferH264),
            embedThumbnail = prefs.getBoolean("embedThumb", d.embedThumbnail),
            embedMetadata = prefs.getBoolean("embedMeta", d.embedMetadata),
            embedChapters = prefs.getBoolean("embedChapters", d.embedChapters),
            subtitles = prefs.getBoolean("subs", d.subtitles),
            subLangs = prefs.getString("subLangs", d.subLangs)!!,
            fragments = prefs.getInt("fragments", d.fragments),
            concurrent = prefs.getInt("concurrent", d.concurrent),
            autoUpdate = prefs.getBoolean("autoUpdate", d.autoUpdate),
            engineAsk = prefs.getBoolean("engineAsk", d.engineAsk),
            appAutoCheck = prefs.getBoolean("appAutoCheck", d.appAutoCheck),
            nightly = prefs.getBoolean("nightly", d.nightly),
            playerClient = prefs.getString("playerClient", d.playerClient)!!,
            fastAnalysis = prefs.getBoolean("fastAnalysis", d.fastAnalysis),
            lightAnalysis = prefs.getBoolean("lightAnalysis", d.lightAnalysis),
            fastClip = prefs.getBoolean("fastClip", d.fastClip),
            // nieznane źródło (np. stare "cda") -> youtube
            searchSource = prefs.getString("searchSource", d.searchSource)!!.takeIf { it == "youtube" || it == "soundcloud" } ?: d.searchSource,
            language = prefs.getString("language", d.language)!!,
            keepScreenOn = prefs.getBoolean("keepScreenOn", d.keepScreenOn),
            pip = prefs.getBoolean("pip", d.pip),
            backgroundPlay = prefs.getBoolean("backgroundPlay", d.backgroundPlay),
            browserPip = prefs.getBoolean("browserPip", d.browserPip),
            browserAudio = prefs.getBoolean("browserAudio", d.browserAudio),
            wifiOnly = prefs.getBoolean("wifiOnly", d.wifiOnly),
            scheduleCharging = prefs.getBoolean("scheduleCharging", d.scheduleCharging),
            scheduleNight = prefs.getBoolean("scheduleNight", d.scheduleNight),
            subsIntervalHours = prefs.getInt("subsInterval", d.subsIntervalHours),
            subsNotify = prefs.getBoolean("subsNotify", d.subsNotify),
            navStyle = prefs.getString("navStyle", d.navStyle)!!,
            navAnim = prefs.getString("navAnim", d.navAnim)!!,
            navAnimEnabled = prefs.getBoolean("navAnimEnabled", d.navAnimEnabled),
            introAnim = prefs.getBoolean("introAnim", d.introAnim),
            transferName = prefs.getString("transferName", d.transferName)!!,
            transferPort = prefs.getInt("transferPort", d.transferPort),
            theme = prefs.getString("theme", d.theme)!!,
        )
    }

    // commit zamiast apply, bo po zmianie języka od razu leci recreate()
    fun update(block: (AppSettings) -> AppSettings) {
        val s = block(_state.value)
        _state.value = s
        prefs.edit(commit = true) {
            putString("kind", s.defaultKind.name)
            putInt("height", s.defaultHeight)
            putString("container", s.container)
            putString("audioFormat", s.audioFormat)
            putString("audioQuality", s.audioQuality)
            putBoolean("h264", s.preferH264)
            putBoolean("embedThumb", s.embedThumbnail)
            putBoolean("embedMeta", s.embedMetadata)
            putBoolean("embedChapters", s.embedChapters)
            putBoolean("subs", s.subtitles)
            putString("subLangs", s.subLangs)
            putInt("fragments", s.fragments)
            putInt("concurrent", s.concurrent)
            putBoolean("autoUpdate", s.autoUpdate)
            putBoolean("engineAsk", s.engineAsk)
            putBoolean("appAutoCheck", s.appAutoCheck)
            putBoolean("nightly", s.nightly)
            putString("playerClient", s.playerClient)
            putBoolean("fastAnalysis", s.fastAnalysis)
            putBoolean("lightAnalysis", s.lightAnalysis)
            putBoolean("fastClip", s.fastClip)
            putString("searchSource", s.searchSource)
            putString("language", s.language)
            putBoolean("keepScreenOn", s.keepScreenOn)
            putBoolean("pip", s.pip)
            putBoolean("backgroundPlay", s.backgroundPlay)
            putBoolean("browserPip", s.browserPip)
            putBoolean("browserAudio", s.browserAudio)
            putBoolean("wifiOnly", s.wifiOnly)
            putBoolean("scheduleCharging", s.scheduleCharging)
            putBoolean("scheduleNight", s.scheduleNight)
            putInt("subsInterval", s.subsIntervalHours)
            putBoolean("subsNotify", s.subsNotify)
            putString("navStyle", s.navStyle)
            putString("navAnim", s.navAnim)
            putBoolean("navAnimEnabled", s.navAnimEnabled)
            putBoolean("introAnim", s.introAnim)
            putString("transferName", s.transferName)
            putInt("transferPort", s.transferPort)
            putString("theme", s.theme)
        }
    }

    var lastUpdateCheck: Long
        get() = prefs.getLong("lastUpdate", 0)
        set(value) = prefs.edit { putLong("lastUpdate", value) }

    fun addHistory(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val list = (listOf(q) + _history.value.filterNot { it.equals(q, ignoreCase = true) }).take(12)
        _history.value = list
        prefs.edit { putString("history", JSONArray(list).toString()) }
    }

    fun clearHistory() {
        _history.value = emptyList()
        prefs.edit { putString("history", "[]") }
    }
}
