package com.slaytercitytv.slaytube.ui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LightMode
import com.slaytercitytv.slaytube.engine.InfoCache
import com.slaytercitytv.slaytube.data.LoginPreset
import com.slaytercitytv.slaytube.data.Network
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.AccountCircle
import android.content.Context
import com.slaytercitytv.slaytube.util.LastReport
import androidx.core.net.toUri
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.PowerManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MotionPhotosOn
import com.slaytercitytv.slaytube.ui.components.NavAnim
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material.icons.rounded.ViewTimeline
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.DownloadKind
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.data.SubscriptionStore
import com.slaytercitytv.slaytube.data.SupportPrompt
import com.slaytercitytv.slaytube.download.DownloadScheduler
import com.slaytercitytv.slaytube.engine.Engine
import com.slaytercitytv.slaytube.ui.MainViewModel
import com.slaytercitytv.slaytube.ui.components.GradientButton
import com.slaytercitytv.slaytube.ui.components.GradientIcon
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.update.AppUpdater
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import com.slaytercitytv.slaytube.update.UpdateState
import com.slaytercitytv.slaytube.util.AppConfig
import com.slaytercitytv.slaytube.util.Fmt
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.ReportRequest
import com.slaytercitytv.slaytube.util.findActivity
import kotlinx.coroutines.launch
import com.slaytercitytv.slaytube.ui.components.SheetOption
import com.slaytercitytv.slaytube.ui.components.SlaySheet
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import android.provider.Settings as AndroidSettings

// zakładki zamiast jednej długiej listy
private enum class Section(val title: Int, val icon: ImageVector) {
    GENERAL(R.string.stab_general, Icons.Rounded.Tune),
    DOWNLOADS(R.string.stab_downloads, Icons.Rounded.Download),
    NETWORK(R.string.stab_network, Icons.Rounded.Public),
    SCHEDULE(R.string.stab_schedule, Icons.Rounded.Schedule),
    ENGINE(R.string.stab_engine, Icons.Rounded.Memory),
    ABOUT(R.string.stab_about, Icons.Rounded.Info),
}

private class Choice(
    val title: String,
    val options: List<Pair<String, String>>,
    val selected: String,
    val icon: ImageVector? = null,
    val onPick: (String) -> Unit,
)

private val languages = listOf("" to "", "pl" to "Polski", "en" to "English", "es" to "Español")

private fun playerClients() = listOf(
    "" to L.s(R.string.client_auto),
    "default,tv_simply,web_safari" to L.s(R.string.client_default_plus),
    "tv_samsung" to "TV Samsung",
    "tv_simply" to "TV Simply",
    "visionos" to "visionOS",
    "web_safari" to "Safari (web)",
    "android_vr" to "Android VR",
    "mweb" to L.s(R.string.client_mweb),
)

private fun kindLabel(k: DownloadKind) = when (k) {
    DownloadKind.VIDEO -> L.s(R.string.tab_video)
    DownloadKind.AUDIO -> L.s(R.string.tab_music)
    DownloadKind.THUMBNAIL -> L.s(R.string.tab_cover)
}

private fun languageLabel(tag: String) =
    if (tag.isBlank()) L.s(R.string.lang_system) else languages.firstOrNull { it.first == tag }?.second ?: tag

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val s by Settings.state.collectAsStateWithLifecycle()
    val engine by Engine.state.collectAsStateWithLifecycle()
    var choice by remember { mutableStateOf<Choice?>(null) }
    var showAbout by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    val net by Network.state.collectAsStateWithLifecycle()
    val accounts by Network.accounts.collectAsStateWithLifecycle()
    val cdaPremium by com.slaytercitytv.slaytube.data.CdaPremium.account.collectAsStateWithLifecycle()
    var showAccounts by remember { mutableStateOf(false) }
    var showProxy by remember { mutableStateOf(false) }
    var login by remember { mutableStateOf<LoginPreset?>(null) }
    var section by rememberSaveable { mutableStateOf(Section.GENERAL) }
    // otwarcie z panelu pobierania (np. błąd "wymaga zalogowania")
    LaunchedEffect(vm.settingsRequest) {
        when (vm.settingsRequest) {
            "accounts" -> { section = Section.NETWORK; showAccounts = true }
            "proxy" -> { section = Section.NETWORK; showProxy = true }
            "network" -> section = Section.NETWORK
        }
        vm.settingsRequest = null
    }
    val updateState by AppUpdater.state.collectAsStateWithLifecycle()
    val updScope = androidx.compose.runtime.rememberCoroutineScope()
    val context = LocalContext.current

    Column(Modifier.fillMaxSize()) {
    Text(
        L.s(R.string.settings_title), style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 12.dp)
    )
    val pager = rememberPagerState(initialPage = section.ordinal) { Section.entries.size }
    val pagerScope = androidx.compose.runtime.rememberCoroutineScope()
    // zakładka zmieniona z kodu (np. błąd w panelu pobierania otwiera Sieć) przewija pager
    LaunchedEffect(section) {
        if (pager.settledPage != section.ordinal && !pager.isScrollInProgress) pager.animateScrollToPage(section.ordinal)
    }
    // po przesunięciu palcem zapamiętuję, gdzie się zatrzymał
    LaunchedEffect(pager.settledPage) { section = Section.entries[pager.settledPage] }
    SectionTabs(Section.entries[pager.currentPage]) { pagerScope.launch { pager.animateScrollToPage(it.ordinal) } }
    // zakładki przesuwane palcem, sąsiednia strona widać już w trakcie ruchu
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
    ) { pageIndex ->
    val page = Section.entries[pageIndex]
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (page == Section.ENGINE) item {
            Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GradientIcon(Icons.Rounded.Memory, size = 46.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(L.s(R.string.engine_card_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                when (val st = engine) {
                                    Engine.State.Initializing -> L.s(R.string.engine_status_starting)
                                    Engine.State.Updating -> L.s(R.string.engine_status_updating)
                                    is Engine.State.Ready -> L.s(
                                        R.string.engine_status_version,
                                        st.version ?: L.s(R.string.engine_status_unknown)
                                    )
                                    is Engine.State.Error -> L.s(R.string.engine_status_error, st.message)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (engine == Engine.State.Updating || engine == Engine.State.Initializing) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = Brand.Pink)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        L.s(R.string.engine_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    GradientButton(
                        text = L.s(R.string.update_engine),
                        subtitle = L.s(if (s.nightly) R.string.channel_nightly_sub else R.string.channel_stable_sub),
                        icon = Icons.Rounded.SystemUpdate,
                        enabled = engine is Engine.State.Ready,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = vm::updateEngine,
                    )
                }
            }
        }

        if (page == Section.GENERAL) item {
            Group(L.s(R.string.group_app)) {
                ChoiceRow(Icons.Rounded.Language, L.s(R.string.language), languageLabel(s.language)) {
                    choice = Choice(
                        L.s(R.string.language),
                        languages.map { (tag, name) -> tag to (if (tag.isBlank()) L.s(R.string.lang_system) else name) },
                        s.language,
                        icon = Icons.Rounded.Language,
                    ) { v ->
                        if (v != Settings.current.language) {
                            Settings.update { it.copy(language = v) }
                            L.refresh()
                            context.findActivity()?.recreate()
                        }
                    }
                }
                ChoiceRow(
                    Icons.Rounded.Menu, L.s(R.string.nav_style),
                    L.s(if (s.navStyle == "drawer") R.string.nav_style_drawer else R.string.nav_style_bottom),
                    L.s(R.string.nav_style_sub),
                ) {
                    choice = Choice(
                        L.s(R.string.nav_style),
                        listOf("bottom" to L.s(R.string.nav_style_bottom), "drawer" to L.s(R.string.nav_style_drawer)),
                        s.navStyle,
                        icon = Icons.Rounded.Menu,
                    ) { v -> Settings.update { it.copy(navStyle = v) } }
                }
                if (s.navStyle != "drawer") {
                    val animNames = mapOf(
                        NavAnim.NOTCH to L.s(R.string.nav_anim_notch),
                        NavAnim.WAVE to L.s(R.string.nav_anim_wave),
                        NavAnim.PILL to L.s(R.string.nav_anim_pill),
                        NavAnim.LINE to L.s(R.string.nav_anim_line),
                    )
                    ChoiceRow(
                        Icons.Rounded.Animation, L.s(R.string.nav_anim),
                        // w wierszu krótka nazwa, pełna tylko w oknie wyboru, inaczej tytuł się zawija
                        L.s(when (s.navAnim) {
                            NavAnim.WAVE -> R.string.nav_anim_wave_short
                            NavAnim.PILL -> R.string.nav_anim_pill_short
                            NavAnim.LINE -> R.string.nav_anim_line_short
                            else -> R.string.nav_anim_notch_short
                        }),
                        L.s(R.string.nav_anim_sub),
                    ) {
                        choice = Choice(L.s(R.string.nav_anim), NavAnim.all.map { it to animNames.getValue(it) }, s.navAnim, icon = Icons.Rounded.Animation) { v ->
                            Settings.update { it.copy(navAnim = v) }
                        }
                    }
                    SwitchRow(Icons.Rounded.MotionPhotosOn, L.s(R.string.nav_anim_on), L.s(R.string.nav_anim_on_sub), s.navAnimEnabled) { v ->
                        Settings.update { it.copy(navAnimEnabled = v) }
                    }
                }
                SwitchRow(Icons.Rounded.AutoAwesome, L.s(R.string.intro_anim), L.s(R.string.intro_anim_sub), s.introAnim) { v ->
                    Settings.update { it.copy(introAnim = v) }
                }
                ChoiceRow(
                    Icons.Rounded.Palette, L.s(R.string.theme),
                    L.s(if (s.theme == "light") R.string.theme_light else R.string.theme_dark),
                ) {
                    choice = Choice(
                        L.s(R.string.theme),
                        listOf("dark" to L.s(R.string.theme_dark), "light" to L.s(R.string.theme_light)),
                        s.theme,
                        icon = Icons.Rounded.Palette,
                    ) { v -> Settings.update { it.copy(theme = v) } }
                }
            }
        }

        if (page == Section.GENERAL) item {
            Group(L.s(R.string.group_screen)) {
                SwitchRow(Icons.Rounded.LightMode, L.s(R.string.keep_screen), L.s(R.string.keep_screen_sub), s.keepScreenOn) { v ->
                    Settings.update { it.copy(keepScreenOn = v) }
                }
            }
        }

        if (page == Section.NETWORK) item {
            Group(L.s(R.string.group_network)) {
                ChoiceRow(
                    Icons.Rounded.AccountCircle, L.s(R.string.accounts_title),
                    (accounts.size + if (cdaPremium != null) 1 else 0).takeIf { it > 0 }?.toString() ?: L.s(R.string.accounts_none),
                    L.s(R.string.accounts_sub),
                ) { showAccounts = true }
                ChoiceRow(
                    Icons.Rounded.VpnLock, L.s(R.string.proxy_title), proxyLabel(net.proxyMode), L.s(R.string.proxy_sub),
                ) { showProxy = true }
                ChoiceRow(
                    Icons.Rounded.Public, L.s(R.string.country_title), countryLabel(net.country), L.s(R.string.country_sub),
                ) {
                    choice = Choice(
                        L.s(R.string.country_title),
                        (listOf("", "never") + Network.countries).map { it to countryLabel(it) },
                        net.country,
                        icon = Icons.Rounded.Public,
                    ) { v ->
                        Network.update { it.copy(country = v) }
                        InfoCache.clear()
                    }
                }
            }
        }

        if (page == Section.ENGINE) item {
            Group(L.s(R.string.group_engine)) {
                SwitchRow(Icons.Rounded.Update, L.s(R.string.auto_update), L.s(R.string.auto_update_sub), s.autoUpdate) { v ->
                    Settings.update { it.copy(autoUpdate = v) }
                }
                if (s.autoUpdate) {
                    SwitchRow(Icons.AutoMirrored.Rounded.HelpOutline, L.s(R.string.engine_ask), L.s(R.string.engine_ask_sub), s.engineAsk) { v ->
                        Settings.update { it.copy(engineAsk = v) }
                    }
                }
                SwitchRow(Icons.Rounded.Science, L.s(R.string.nightly), L.s(R.string.nightly_sub), s.nightly) { v ->
                    Settings.update { it.copy(nightly = v) }
                }
                ChoiceRow(
                    Icons.Rounded.Tag, L.s(R.string.player_client),
                    playerClients().firstOrNull { it.first == s.playerClient }?.second ?: s.playerClient
                ) {
                    choice = Choice(L.s(R.string.player_client), playerClients(), s.playerClient, icon = Icons.Rounded.Tag) { v ->
                        Settings.update { it.copy(playerClient = v) }
                    }
                }
                SwitchRow(Icons.Rounded.Speed, L.s(R.string.fast_analysis), L.s(R.string.fast_analysis_sub), s.fastAnalysis) { v ->
                    Settings.update { it.copy(fastAnalysis = v) }
                }
                SwitchRow(Icons.Rounded.Compress, L.s(R.string.light_analysis), L.s(R.string.light_analysis_sub), s.lightAnalysis) { v ->
                    Settings.update { it.copy(lightAnalysis = v) }
                    com.slaytercitytv.slaytube.engine.InfoCache.clear()
                }
            }
        }

        if (page == Section.DOWNLOADS) item {
            Group(L.s(R.string.group_defaults)) {
                ChoiceRow(Icons.Rounded.Layers, L.s(R.string.default_type), kindLabel(s.defaultKind)) {
                    choice = Choice(
                        L.s(R.string.default_type),
                        DownloadKind.entries.map { it.name to kindLabel(it) },
                        s.defaultKind.name,
                        icon = Icons.Rounded.Layers,
                    ) { v -> Settings.update { it.copy(defaultKind = DownloadKind.valueOf(v)) } }
                }
                ChoiceRow(Icons.Rounded.HighQuality, L.s(R.string.preferred_quality), Fmt.quality(s.defaultHeight)) {
                    choice = Choice(
                        L.s(R.string.preferred_quality),
                        listOf(4320, 2160, 1440, 1080, 720, 480, 360).map { it.toString() to Fmt.quality(it) },
                        s.defaultHeight.toString(),
                        icon = Icons.Rounded.HighQuality,
                    ) { v -> Settings.update { it.copy(defaultHeight = v.toInt()) } }
                }
                ChoiceRow(Icons.Rounded.VideoSettings, L.s(R.string.video_container), s.container.uppercase()) {
                    choice = Choice(L.s(R.string.video_container), listOf("mp4" to "MP4", "mkv" to "MKV"), s.container, icon = Icons.Rounded.VideoSettings) { v ->
                        Settings.update { it.copy(container = v) }
                    }
                }
                SwitchRow(
                    Icons.Rounded.Bolt, L.s(R.string.prefer_h264), L.s(R.string.prefer_h264_sub), s.preferH264
                ) { v -> Settings.update { it.copy(preferH264 = v) } }
                ChoiceRow(Icons.Rounded.MusicNote, L.s(R.string.audio_format), s.audioFormat.uppercase()) {
                    choice = Choice(
                        L.s(R.string.audio_format),
                        listOf("mp3", "m4a", "opus", "flac", "wav").map { it to it.uppercase() },
                        s.audioFormat,
                        icon = Icons.Rounded.MusicNote,
                    ) { v -> Settings.update { it.copy(audioFormat = v) } }
                }
                ChoiceRow(Icons.Rounded.GraphicEq, L.s(R.string.mp3_bitrate), s.audioQuality.removeSuffix("K") + " kbps") {
                    choice = Choice(
                        L.s(R.string.mp3_bitrate),
                        listOf("320K", "256K", "192K", "128K").map { it to it.removeSuffix("K") + " kbps" },
                        s.audioQuality,
                        icon = Icons.Rounded.GraphicEq,
                    ) { v -> Settings.update { it.copy(audioQuality = v) } }
                }
            }
        }

        if (page == Section.DOWNLOADS) item {
            Group(L.s(R.string.group_processing)) {
                SwitchRow(Icons.Rounded.Photo, L.s(R.string.embed_thumb), L.s(R.string.embed_thumb_sub), s.embedThumbnail) { v ->
                    Settings.update { it.copy(embedThumbnail = v) }
                }
                SwitchRow(Icons.Rounded.Info, L.s(R.string.embed_meta), L.s(R.string.embed_meta_sub), s.embedMetadata) { v ->
                    Settings.update { it.copy(embedMetadata = v) }
                }
                SwitchRow(Icons.Rounded.ViewTimeline, L.s(R.string.chapters), L.s(R.string.chapters_sub), s.embedChapters) { v ->
                    Settings.update { it.copy(embedChapters = v) }
                }
                SwitchRow(Icons.Rounded.ContentCut, L.s(R.string.fast_clip), L.s(R.string.fast_clip_sub), s.fastClip) { v ->
                    Settings.update { it.copy(fastClip = v) }
                }
                SwitchRow(Icons.Rounded.Subtitles, L.s(R.string.subtitles), L.s(R.string.subtitles_sub, s.subLangs), s.subtitles) { v ->
                    Settings.update { it.copy(subtitles = v) }
                }
                ChoiceRow(Icons.Rounded.Subtitles, L.s(R.string.sub_langs), s.subLangs) {
                    choice = Choice(
                        L.s(R.string.sub_langs),
                        listOf(
                            "pl,en" to L.s(R.string.sl_pl_en), "pl" to L.s(R.string.sl_pl), "en" to L.s(R.string.sl_en),
                            "es,en" to L.s(R.string.sl_es_en), "all" to L.s(R.string.sl_all)
                        ),
                        s.subLangs,
                        icon = Icons.Rounded.Subtitles,
                    ) { v -> Settings.update { it.copy(subLangs = v) } }
                }
            }
        }

        if (page == Section.GENERAL) item {
            Group(L.s(R.string.group_player)) {
                SwitchRow(Icons.Rounded.PictureInPictureAlt, L.s(R.string.pip), L.s(R.string.pip_sub), s.pip) { v ->
                    Settings.update { it.copy(pip = v) }
                }
                SwitchRow(Icons.Rounded.Headphones, L.s(R.string.background), L.s(R.string.background_sub), s.backgroundPlay) { v ->
                    Settings.update { it.copy(backgroundPlay = v) }
                }
            }
        }

        if (page == Section.GENERAL) item {
            Group(L.s(R.string.group_browser_play)) {
                SwitchRow(Icons.Rounded.PictureInPictureAlt, L.s(R.string.browser_pip), L.s(R.string.browser_pip_sub), s.browserPip) { v ->
                    Settings.update { it.copy(browserPip = v) }
                }
                SwitchRow(Icons.Rounded.Headphones, L.s(R.string.browser_audio), L.s(R.string.browser_audio_sub), s.browserAudio) { v ->
                    Settings.update { it.copy(browserAudio = v) }
                }
            }
        }

        if (page == Section.DOWNLOADS) item {
            Group(L.s(R.string.group_performance)) {
                ChoiceRow(Icons.Rounded.Speed, L.s(R.string.fragments), "${s.fragments}", L.s(R.string.fragments_sub)) {
                    choice = Choice(
                        L.s(R.string.fragments), listOf(1, 2, 4, 8, 16).map { it.toString() to "$it" }, s.fragments.toString(),
                        icon = Icons.Rounded.Speed,
                    ) { v -> Settings.update { it.copy(fragments = v.toInt()) } }
                }
                ChoiceRow(Icons.Rounded.Layers, L.s(R.string.concurrent), "${s.concurrent}", L.s(R.string.concurrent_sub)) {
                    choice = Choice(
                        L.s(R.string.concurrent), listOf(1, 2, 3, 4).map { it.toString() to "$it" }, s.concurrent.toString(),
                        icon = Icons.Rounded.Layers,
                    ) { v ->
                        Settings.update { it.copy(concurrent = v.toInt()) }
                        vm.toast(L.s(R.string.concurrent_toast))
                    }
                }
            }
        }

        if (page == Section.SCHEDULE) item {
            Group(L.s(R.string.group_schedule)) {
                SwitchRow(Icons.Rounded.Wifi, L.s(R.string.wifi_only), L.s(R.string.wifi_only_sub), s.wifiOnly) { v ->
                    Settings.update { it.copy(wifiOnly = v) }
                    DownloadScheduler.enqueueWork(context)
                }
                SwitchRow(Icons.Rounded.BatteryChargingFull, L.s(R.string.sched_charging), L.s(R.string.sched_charging_sub), s.scheduleCharging) { v ->
                    Settings.update { it.copy(scheduleCharging = v) }
                    DownloadScheduler.enqueueWork(context)
                }
                SwitchRow(
                    Icons.Rounded.Bedtime, L.s(R.string.sched_night),
                    L.s(R.string.sched_night_sub, DownloadScheduler.NIGHT_START, DownloadScheduler.NIGHT_END), s.scheduleNight
                ) { v ->
                    Settings.update { it.copy(scheduleNight = v) }
                    DownloadScheduler.enqueueWork(context)
                }
                ChoiceRow(Icons.Rounded.BatterySaver, L.s(R.string.battery_opt), "", L.s(R.string.battery_opt_sub)) {
                    openBatterySettings(context)
                }
            }
        }

        if (page == Section.SCHEDULE) item {
            Group(L.s(R.string.group_subs)) {
                ChoiceRow(Icons.Rounded.Schedule, L.s(R.string.subs_interval), L.s(R.string.every_hours, s.subsIntervalHours)) {
                    choice = Choice(
                        L.s(R.string.subs_interval),
                        listOf(1, 3, 6, 12, 24).map { it.toString() to L.s(R.string.every_hours, it) },
                        s.subsIntervalHours.toString(),
                        icon = Icons.Rounded.Schedule,
                    ) { v ->
                        Settings.update { it.copy(subsIntervalHours = v.toInt()) }
                        SubscriptionStore.schedule(context, replace = true)
                    }
                }
                SwitchRow(Icons.Rounded.NotificationsActive, L.s(R.string.subs_notify), L.s(R.string.subs_notify_sub), s.subsNotify) { v ->
                    Settings.update { it.copy(subsNotify = v) }
                }
            }
        }

        if (page == Section.GENERAL) item {
            Group(L.s(R.string.group_storage)) {
                InfoRow(Icons.Rounded.Folder, L.s(R.string.files_location), L.s(R.string.files_location_value))
                ActionRow(Icons.Rounded.History, L.s(R.string.clear_history)) {
                    Settings.clearHistory()
                    vm.toast(L.s(R.string.history_cleared))
                }
            }
        }

        if (page == Section.ABOUT) item {
            Group(L.s(R.string.about)) {
                ChoiceRow(Icons.Rounded.Info, L.s(R.string.about), "", L.s(R.string.about_sub)) { showAbout = true }
                ChoiceRow(
                    Icons.Rounded.SystemUpdate,
                    L.s(R.string.app_update_check),
                    when (val u = updateState) {
                        UpdateState.Checking -> L.s(R.string.about_checking)
                        UpdateState.UpToDate -> L.s(R.string.app_up_to_date)
                        is UpdateState.Available -> "v" + u.release.version
                        is UpdateState.Downloading -> "${(u.progress * 100).toInt()}%"
                        is UpdateState.Failed -> L.s(R.string.app_update_error)
                        else -> ""
                    },
                    L.s(R.string.app_update_sub, AppConfig.versionName(context)),
                ) {
                    updScope.launch {
                        val r = AppUpdater.check(context)
                        if (r is UpdateState.UpToDate) vm.toast(L.s(R.string.app_up_to_date_toast))
                        if (r is UpdateState.Failed) vm.toast(L.s(R.string.update_failed, r.message))
                    }
                }
                SwitchRow(Icons.Rounded.Autorenew, L.s(R.string.app_auto_check), L.s(R.string.app_auto_check_sub), s.appAutoCheck) { v ->
                    Settings.update { it.copy(appAutoCheck = v) }
                }
                val lastReport = remember(vm.report) { LastReport.load(context) }
                ChoiceRow(
                    Icons.Rounded.BugReport,
                    L.s(R.string.report_title),
                    "",
                    lastReport?.let {
                        L.s(R.string.report_settings_last, java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(it.time)))
                    } ?: L.s(R.string.report_settings_sub),
                ) {
                    // zawsze ostatni złapany błąd, a jak nie ma to zwykłe zgłoszenie
                    vm.report = lastReport ?: ReportRequest(ReportRequest.Kind.GENERAL)
                }
                ChoiceRow(Icons.Rounded.Gavel, L.s(R.string.licenses_title), "", L.s(R.string.licenses_settings_sub)) { showLicenses = true }
                if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    ActionRow(Icons.Rounded.Coffee, L.s(R.string.test_support_prompt)) { SupportPrompt.forceShow() }
                }
            }
        }

        if (page == Section.ABOUT) item {
            Text(
                L.s(R.string.footer),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
            )
        }
    }
    }
    }

    if (showAbout) AboutDialog(onDismiss = { showAbout = false })
    if (showLicenses) LicensesDialog(onDismiss = { showLicenses = false })
    if (showAccounts && login == null) {
        AccountsDialog(onDismiss = { showAccounts = false }, onLogin = { login = it })
    }
    login?.let { p ->
        LoginDialog(
            preset = p,
            onFinished = { saved ->
                login = null
                InfoCache.clear()
                vm.toast(if (saved > 0) L.s(R.string.login_saved, p.name) else L.s(R.string.login_nothing))
            },
            onCancel = { login = null },
        )
    }
    if (showProxy) ProxyDialog(onDismiss = { showProxy = false })

    choice?.let { c ->
        SlaySheet(title = c.title, icon = c.icon, onDismiss = { choice = null }) { close ->
            c.options.forEach { (value, label) ->
                SheetOption(value == c.selected, label) {
                    c.onPick(value)
                    close()
                }
            }
        }
    }
}

@Composable
private fun SectionTabs(selected: Section, onSelect: (Section) -> Unit) {
    val scroll = rememberScrollState()
    val positions = remember { mutableMapOf<Section, Int>() }
    // po przełączeniu gestem wybrana zakładka ma być widoczna
    LaunchedEffect(selected) {
        positions[selected]?.let { scroll.animateScrollTo((it - 120).coerceAtLeast(0)) }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(scroll)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Section.entries.forEach { sec ->
            FilterChip(
                modifier = Modifier.onGloballyPositioned { positions[sec] = it.positionInParent().x.toInt() },
                selected = sec == selected,
                onClick = { onSelect(sec) },
                label = { Text(L.s(sec.title)) },
                leadingIcon = { Icon(sec.icon, null, Modifier.size(18.dp)) },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Brand.Pink,
                    selectedLabelColor = Color.White,
                    selectedLeadingIconColor = Color.White,
                ),
            )
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = Brand.Pink,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
        )
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(vertical = 6.dp)) { content() }
        }
    }
}

@Composable
private fun RowIcon(icon: ImageVector) {
    androidx.compose.foundation.layout.Box(
        Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedThumbColor = Color.White
            )
        )
    }
}

@Composable
private fun ChoiceRow(icon: ImageVector, title: String, value: String, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.labelLarge, color = Brand.Pink)
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon)
        Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

private fun openBatterySettings(context: Context) {
    val pm = context.getSystemService(PowerManager::class.java)
    val intent = if (pm?.isIgnoringBatteryOptimizations(context.packageName) == true) {
        Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    } else {
        Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, ("package:" + context.packageName).toUri())
    }
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
