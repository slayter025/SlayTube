@file:OptIn(ExperimentalLayoutApi::class)

package com.slaytercitytv.slaytube.ui.home

import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Cloud
import com.slaytercitytv.slaytube.engine.EngineHost
import com.slaytercitytv.slaytube.sites.Sites
import android.content.ClipboardManager
import kotlin.time.Duration.Companion.milliseconds
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.DownloadStore
import com.slaytercitytv.slaytube.data.SearchItem
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.data.TaskStatus
import com.slaytercitytv.slaytube.engine.Engine
import com.slaytercitytv.slaytube.ui.MainActivity
import com.slaytercitytv.slaytube.ui.MainViewModel
import com.slaytercitytv.slaytube.ui.components.AppLogo
import com.slaytercitytv.slaytube.ui.components.ErrorCard
import com.slaytercitytv.slaytube.ui.components.GradientIcon
import com.slaytercitytv.slaytube.ui.components.Shimmer
import com.slaytercitytv.slaytube.ui.components.StatusDot
import com.slaytercitytv.slaytube.ui.components.Thumbnail
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.ui.theme.gradient
import com.slaytercitytv.slaytube.util.Fmt
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.Links
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun readClipboardUrl(context: Context): String? {
    return try {
        val cm = context.getSystemService(ClipboardManager::class.java)
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        val text = clip.getItemAt(0).coerceToText(context)?.toString() ?: return null
        Links.extract(text)
    } catch (e: Exception) {
        null
    }
}

@Composable
fun HomeScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val history by Settings.searchHistory.collectAsStateWithLifecycle()
    var clipUrl by remember { mutableStateOf<String?>(null) }
    var dismissedClip by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LifecycleResumeEffect(Unit) {
        val job = scope.launch {
            delay(400.milliseconds) // schowek dopiero jak okno ma focus
            val url = readClipboardUrl(context)
            // YT od razu, inne linki tylko jak silnik zna tę stronę (żeby nie łapać byle jakich linków)
            clipUrl = when {
                url == null -> null
                Sites.isYouTube(url) -> url
                else -> url.takeIf { EngineHost.match(it) != null }
            }
        }
        onPauseOrDispose { job.cancel() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") { Header(vm.openDrawer) }
        item(key = "search") { SearchField(vm) }

        val clip = clipUrl
        if (clip != null && clip != dismissedClip && vm.sheet == null) {
            item(key = "clip") {
                ClipboardCard(
                    url = clip,
                    onOpen = { dismissedClip = clip; vm.openSheet(clip) },
                    onDismiss = { dismissedClip = clip },
                )
            }
        }

        when {
            vm.searching -> {
                items(4, key = { "sh$it" }) { SearchPlaceholder() }
            }
            vm.searchError != null -> {
                item(key = "err") { ErrorCard(vm.searchError!!, onRetry = { vm.search() }) }
            }
            vm.results.isNotEmpty() -> {
                item(key = "res_title") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            L.s(R.string.results_for, vm.lastQuery ?: ""),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = vm::clearSearch) { Text(L.s(R.string.cd_clear)) }
                    }
                }
                items(vm.results, key = { it.id }) { item ->
                    VideoCard(
                        item = item,
                        onClick = { vm.openSheet(item.url, item) },
                        onOpenInBrowser = { vm.browserRequest = item.url },
                    )
                }
            }
            else -> {
                if (history.isNotEmpty()) {
                    item(key = "history") {
                        HistoryRow(history, onPick = { vm.query = it; vm.search(it) }, onClear = Settings::clearHistory)
                    }
                }
                item(key = "hero") { Hero(onBrowser = { vm.tab = 1 }) }
                item(key = "recent") { RecentStrip(vm) }
            }
        }
    }
}

@Composable
private fun Header(onMenu: (() -> Unit)?) {
    val engine by Engine.state.collectAsStateWithLifecycle()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onMenu != null) {
            IconButton(onClick = onMenu, modifier = Modifier.padding(end = 4.dp)) {
                Icon(Icons.Rounded.Menu, L.s(R.string.cd_menu))
            }
        }
        AppLogo(size = 40.dp)
        Spacer(Modifier.width(12.dp))
        // nazwa dopasowuje rozmiar do miejsca, zawsze jedna linia
        androidx.compose.foundation.text.BasicText(
            "SlayTube",
            style = MaterialTheme.typography.headlineMedium.gradient(),
            maxLines = 1,
            softWrap = false,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
                minFontSize = 14.sp,
                maxFontSize = if (onMenu != null) 24.sp else MaterialTheme.typography.headlineMedium.fontSize,
                stepSize = 0.5.sp,
            ),
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        val (color, text) = when (val s = engine) {
            Engine.State.Initializing -> Brand.Amber to L.s(R.string.engine_starting)
            Engine.State.Updating -> Brand.Cyan to L.s(R.string.engine_updating_short)
            is Engine.State.Ready -> Brand.Green to L.s(R.string.engine_version, s.version ?: "").trim()
            is Engine.State.Error -> MaterialTheme.colorScheme.error to L.s(R.string.engine_error_short)
        }
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusDot(color)
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SearchField(vm: MainViewModel) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    val isUrl = Links.looksLikeUrl(vm.query)
    val settings by Settings.state.collectAsStateWithLifecycle()
    val src = settings.searchSource
    val sc = src == "soundcloud"
    val srcIcon = if (sc) Icons.Rounded.Cloud else Icons.Rounded.SmartDisplay
    var sourceMenu by remember { mutableStateOf(false) }
    val submit = {
        keyboard?.hide()
        focus.clearFocus()
        vm.search()
    }
    OutlinedTextField(
        value = vm.query,
        onValueChange = { vm.query = it },
        modifier = Modifier.fillMaxWidth(),
        placeholder = {
            Text(
                L.s(if (sc) R.string.search_hint_sc else R.string.search_hint),
                maxLines = 1,
            )
        },
        leadingIcon = {
            if (isUrl) {
                Icon(Icons.Rounded.Link, null, tint = MaterialTheme.colorScheme.primary)
            } else {
                // gdzie szukać: ikona mówi skąd, strzałka że da się zmienić
                Box {
                    Row(
                        Modifier
                            .padding(start = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { sourceMenu = true }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            srcIcon,
                            L.s(R.string.cd_search_source),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Icon(Icons.Rounded.ArrowDropDown, null, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = sourceMenu, onDismissRequest = { sourceMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(L.s(R.string.search_in_youtube)) },
                            leadingIcon = { Icon(Icons.Rounded.SmartDisplay, null) },
                            trailingIcon = { if (!sc) Icon(Icons.Rounded.Check, null) },
                            onClick = { sourceMenu = false; vm.setSearchSource("youtube") },
                        )
                        DropdownMenuItem(
                            text = { Text(L.s(R.string.search_in_soundcloud)) },
                            leadingIcon = { Icon(Icons.Rounded.Cloud, null) },
                            trailingIcon = { if (sc) Icon(Icons.Rounded.Check, null) },
                            onClick = { sourceMenu = false; vm.setSearchSource("soundcloud") },
                        )

                    }
                }
            }
        },
        trailingIcon = {
            if (vm.query.isNotEmpty()) {
                Row {
                    IconButton(onClick = { vm.query = "" }) { Icon(Icons.Rounded.Close, L.s(R.string.cd_clear)) }
                    FilledTonalIconButton(
                        onClick = submit,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(if (isUrl) Icons.Rounded.Download else Icons.Rounded.Search, L.s(R.string.cd_search))
                    }
                }
            } else {
                IconButton(onClick = {
                    val c = runCatching {
                        context.getSystemService(ClipboardManager::class.java).primaryClip
                            ?.getItemAt(0)?.coerceToText(context)?.toString()
                    }.getOrNull()
                    if (!c.isNullOrBlank()) {
                        vm.query = Links.extract(c) ?: c
                        if (Links.looksLikeUrl(vm.query)) vm.search()
                    } else vm.toast(L.s(R.string.clipboard_empty))
                }) { Icon(Icons.Rounded.ContentPaste, L.s(R.string.cd_paste)) }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(22.dp),
        keyboardOptions = KeyboardOptions(imeAction = if (isUrl) ImeAction.Go else ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { submit() }, onGo = { submit() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        ),
    )
}

@Composable
private fun ClipboardCard(url: String, onOpen: () -> Unit, onDismiss: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            GradientIcon(Icons.Rounded.ContentPaste, size = 38.dp, brush = Brand.cool)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    L.s(R.string.clip_title) + (Sites.label(url)?.let { " • $it" } ?: ""),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    url, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                )
            }
            TextButton(onClick = onOpen) { Text(L.s(R.string.action_download)) }
            IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, L.s(R.string.cd_hide)) }
        }
    }
}

@Composable
private fun VideoCard(item: SearchItem, onClick: () -> Unit, onOpenInBrowser: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
    ) {
        Thumbnail(item.thumbnail, Modifier.fillMaxWidth(), duration = Fmt.duration(item.duration), corner = 22.dp)
        Row(Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(
                    listOfNotNull(item.channel, Fmt.views(item.viewCount)).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onOpenInBrowser) {
                Icon(Icons.Rounded.Share, L.s(R.string.cd_open_in_browser), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalIconButton(
                onClick = onClick,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary,
                )
            ) { Icon(Icons.Rounded.Download, L.s(R.string.action_download)) }
        }
    }
}

@Composable
private fun SearchPlaceholder() {
    Column {
        Shimmer(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f), corner = 22.dp
        )
        Spacer(Modifier.height(10.dp))
        Shimmer(
            Modifier
                .fillMaxWidth(0.85f)
                .height(16.dp)
        )
        Spacer(Modifier.height(6.dp))
        Shimmer(
            Modifier
                .fillMaxWidth(0.5f)
                .height(12.dp)
        )
    }
}

@Composable
private fun HistoryRow(history: List<String>, onPick: (String) -> Unit, onClear: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(L.s(R.string.recent_searches), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onClear) { Text(L.s(R.string.cd_clear)) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            history.forEach { q ->
                Text(
                    q,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
                        .clickable { onPick(q) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun Hero(onBrowser: () -> Unit) {
    var showSites by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Brand.Red.copy(alpha = 0.28f), Brand.Violet.copy(alpha = 0.22f), Color.Transparent)
                )
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(28.dp))
            .padding(20.dp)
    ) {
        Text(L.s(R.string.hero_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(6.dp))
        Text(
            L.s(R.string.hero_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Feature(Icons.Rounded.HighQuality, L.s(R.string.feat_8k), L.s(R.string.feat_8k_sub), Modifier.weight(1f))
            Feature(Icons.Rounded.GraphicEq, L.s(R.string.feat_music), L.s(R.string.feat_music_sub), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Feature(Icons.Rounded.VideoLibrary, L.s(R.string.feat_playlists), L.s(R.string.feat_playlists_sub), Modifier.weight(1f))
            Feature(Icons.Rounded.AutoAwesome, L.s(R.string.feat_noads), L.s(R.string.feat_noads_sub), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        // jak się nie mieszczą obok siebie, drugi przycisk spada niżej
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onBrowser) { Text(L.s(R.string.open_browser), maxLines = 1) }
            TextButton(onClick = { showSites = true }) { Text(L.s(R.string.sites_button), maxLines = 1) }
        }
    }
    if (showSites) SitesDialog(onDismiss = { showSites = false })
}

@Composable
private fun Feature(icon: ImageVector, title: String, subtitle: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.8f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RecentStrip(vm: MainViewModel) {
    val tasks by DownloadStore.tasks.collectAsStateWithLifecycle()
    val recent = tasks.filter { it.status == TaskStatus.DONE }.take(6)
    if (recent.isEmpty()) return
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L.s(R.string.recently_downloaded), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.tab = MainActivity.TAB_LIBRARY }) { Text(L.s(R.string.see_all)) }
        }
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(recent, key = { it.id }) { t ->
                Column(
                    Modifier
                        .width(200.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { vm.tab = MainActivity.TAB_LIBRARY }
                ) {
                    Thumbnail(t.thumbnail, Modifier.fillMaxWidth(), badge = t.spec.label(), corner = 16.dp)
                    Spacer(Modifier.height(6.dp))
                    Text(t.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
