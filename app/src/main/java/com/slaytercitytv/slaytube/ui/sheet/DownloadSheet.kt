@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.slaytercitytv.slaytube.ui.sheet

import com.slaytercitytv.slaytube.sites.Sites
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.DownloadKind
import com.slaytercitytv.slaytube.data.DownloadSpec
import com.slaytercitytv.slaytube.data.MediaInfo
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.ui.SheetState
import com.slaytercitytv.slaytube.ui.components.ErrorCard
import com.slaytercitytv.slaytube.ui.components.GradientButton
import com.slaytercitytv.slaytube.ui.components.Pill
import com.slaytercitytv.slaytube.ui.components.Shimmer
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.util.Fmt
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.Links

private val audioFormats = listOf("mp3", "m4a", "opus", "flac", "wav")
private val mp3Qualities = listOf("320K", "256K", "192K", "128K")

@Composable
fun DownloadSheet(
    state: SheetState,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onDownload: (DownloadSpec, Boolean) -> Unit,
    onStream: () -> Unit,
    subscribed: Boolean = false,
    onSubscribe: (() -> Unit)? = null,
    onOpenSettings: ((String) -> Unit)? = null,
) {
    // lekkie przesunięcie palcem nie zamyka panelu, dopiero wyraźne zsunięcie w dół
    val (sheetState, touch) = com.slaytercitytv.slaytube.ui.components.rememberSlaySheetState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(touch),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
        BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outline)
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding()
        ) {
            val info = state.info
            HeaderCard(
                title = info?.title ?: state.preview?.title,
                uploader = info?.uploader ?: state.preview?.channel,
                views = info?.viewCount ?: state.preview?.viewCount,
                duration = info?.duration ?: state.preview?.duration,
                thumbnail = info?.thumbnail ?: state.preview?.thumbnail,
                playlistCount = info?.takeIf { it.isPlaylist }?.entryCount,
                live = info?.isLive == true,
                source = Sites.badge(state.url),
            )
            Spacer(Modifier.height(18.dp))

            AnimatedContent(
                targetState = when {
                    state.loading -> 0
                    state.error != null -> 1
                    else -> 2
                },
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "sheet",
            ) { phase ->
                when (phase) {
                    0 -> LoadingOptions()
                    1 -> {
                        val err = state.error ?: L.s(R.string.error_generic)
                        // logowanie / blokada regionalna -> od razu przycisk do właściwych ustawień
                        val fix = when (err) {
                            L.s(R.string.err_login), L.s(R.string.err_premium), L.s(R.string.err_cda_session) -> "accounts"
                            L.s(R.string.err_geo) -> "proxy"
                            L.s(R.string.err_refused) -> "network"
                            else -> null
                        }
                        ErrorCard(
                            err,
                            onRetry = onRetry,
                            actionLabel = fix?.let {
                                L.s(when (it) { "accounts" -> R.string.fix_login; "network" -> R.string.fix_network; else -> R.string.fix_proxy })
                            },
                            onAction = if (fix != null && onOpenSettings != null) ({ onOpenSettings(fix) }) else null,
                        )
                    }
                    else -> info?.let { Options(it, state, onDownload, onStream, subscribed, onSubscribe) }
                }
            }
            // czasy analizy, tylko debug
            val debuggable = (LocalContext.current.applicationInfo.flags and
                android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
            if (debuggable && state.timing != null) {
                Text(
                    "⏱ " + state.timing,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
        }
    }
}

@Composable
private fun HeaderCard(
    title: String?,
    uploader: String?,
    views: Long?,
    duration: Long?,
    thumbnail: String?,
    playlistCount: Int?,
    live: Boolean,
    source: String? = null,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        if (thumbnail != null) {
            AsyncImage(
                model = thumbnail, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent, 0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f)
                    )
                )
        )
        // skąd jest film (dla YT nie pokazuję, to domyślne źródło)
        if (source != null) {
            Tag(source, Color.Black.copy(alpha = 0.7f), Modifier.align(Alignment.TopStart).padding(10.dp))
        }
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (live) Tag(L.s(R.string.live), Brand.Red)
            if (playlistCount != null) Tag(L.s(R.string.playlist_count, playlistCount), Brand.Violet)
            Fmt.duration(duration)?.let { Tag(it, Color.Black.copy(alpha = 0.7f)) }
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
        ) {
            if (title != null) {
                Text(
                    title, color = Color.White, style = MaterialTheme.typography.titleLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            } else {
                Shimmer(
                    Modifier
                        .fillMaxWidth(0.7f)
                        .height(20.dp)
                )
            }
            val meta = listOfNotNull(uploader, Fmt.views(views)).joinToString(" • ")
            if (meta.isNotEmpty()) {
                Text(
                    meta, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun Tag(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
private fun LoadingOptions() {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp, color = Brand.Pink)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(L.s(R.string.analyzing_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    L.s(R.string.analyzing_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(3) {
                Shimmer(
                    Modifier
                        .weight(1f)
                        .height(44.dp), corner = 16.dp
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(4) {
                Shimmer(
                    Modifier
                        .weight(1f)
                        .height(52.dp), corner = 16.dp
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Shimmer(
            Modifier
                .fillMaxWidth()
                .height(56.dp), corner = 20.dp
        )
    }
}

@Composable
private fun Options(
    info: MediaInfo,
    state: SheetState,
    onDownload: (DownloadSpec, Boolean) -> Unit,
    onStream: () -> Unit,
    subscribed: Boolean,
    onSubscribe: (() -> Unit)?,
) {
    val settings by Settings.state.collectAsStateWithLifecycle()
    // samo audio (np. SoundCloud) -> od razu Muzyka
    var kind by remember(info.id) {
        mutableStateOf(if (!info.hasVideo && settings.defaultKind == DownloadKind.VIDEO) DownloadKind.AUDIO else settings.defaultKind)
    }
    val defaultHeight = info.heights.firstOrNull { it <= settings.defaultHeight } ?: info.heights.lastOrNull() ?: 0
    var height by remember(info.id) { mutableIntStateOf(defaultHeight) }
    var heightTouched by remember(info.id) { mutableStateOf(false) }
    // po pełnej analizie mogą dojść jakości, dopasowuję wybór jeśli user nic nie klikał
    LaunchedEffect(info.heights) {
        if (!heightTouched || height !in info.heights) height = defaultHeight
    }
    var container by remember(info.id) { mutableStateOf(settings.container) }
    var audioFormat by remember(info.id) { mutableStateOf(settings.audioFormat) }
    var audioQuality by remember(info.id) { mutableStateOf(settings.audioQuality) }
    val mixedPlaylist = !info.isPlaylist && Links.hasPlaylist(state.url)
    var wholePlaylist by remember(info.id) { mutableStateOf(false) }
    val duration = info.duration ?: 0L
    val canClip = !info.isPlaylist && !info.isLive && duration >= 5
    var clipRange by remember(info.id) { mutableStateOf<Pair<Long, Long>?>(null) }
    var editingClip by remember(info.id) { mutableStateOf(false) }

    Column {
        // typ
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (info.hasVideo) {
                Pill(kind == DownloadKind.VIDEO, { kind = DownloadKind.VIDEO }, Modifier.weight(1f), L.s(R.string.tab_video), icon = Icons.Rounded.Movie)
            }
            Pill(kind == DownloadKind.AUDIO, { kind = DownloadKind.AUDIO }, Modifier.weight(1f), L.s(R.string.tab_music), icon = Icons.Rounded.MusicNote)
            Pill(kind == DownloadKind.THUMBNAIL, { kind = DownloadKind.THUMBNAIL }, Modifier.weight(1f), L.s(R.string.tab_cover), icon = Icons.Rounded.Image)
        }
        Spacer(Modifier.height(if (state.refining) 12.dp else 18.dp))
        if (state.refining) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 2.dp, bottom = 12.dp)) {
                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    L.s(R.string.analysis_refining),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when (kind) {
            DownloadKind.VIDEO -> {
                Label(L.s(R.string.label_quality))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // strona nie podała jakości -> jedna opcja "najlepsza dostępna"
                    info.heights.ifEmpty { listOf(0) }.forEach { h ->
                        val fps = info.fpsByHeight[h]?.takeIf { it > 30 }
                        Pill(
                            selected = height == h,
                            onClick = { height = h; heightTouched = true },
                            label = Fmt.quality(h) + (fps?.let { " $it" } ?: ""),
                            sublabel = Fmt.bytes(info.sizeByHeight[h])?.let { "~$it" },
                            badge = Fmt.qualityBadge(h),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Label(L.s(R.string.label_container))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(container == "mp4", { container = "mp4" }, label = "MP4", sublabel = L.s(R.string.mp4_sub))
                    Pill(container == "mkv", { container = "mkv" }, label = "MKV", sublabel = L.s(R.string.mkv_sub))
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToggleChip(L.s(R.string.chip_subtitles), settings.subtitles, Icons.Rounded.Subtitles) {
                        Settings.update { s -> s.copy(subtitles = it) }
                    }
                    ToggleChip(L.s(R.string.tab_cover), settings.embedThumbnail, Icons.Rounded.Photo) {
                        Settings.update { s -> s.copy(embedThumbnail = it) }
                    }
                }
            }
            DownloadKind.AUDIO -> {
                Label(L.s(R.string.label_format))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    audioFormats.forEach { f ->
                        Pill(
                            selected = audioFormat == f,
                            onClick = { audioFormat = f },
                            label = f.uppercase(),
                            sublabel = when (f) {
                                "mp3" -> L.s(R.string.fmt_mp3_sub)
                                "m4a" -> L.s(R.string.fmt_m4a_sub)
                                "opus" -> L.s(R.string.fmt_opus_sub)
                                "flac" -> L.s(R.string.fmt_flac_sub)
                                else -> L.s(R.string.fmt_wav_sub)
                            }
                        )
                    }
                }
                if (audioFormat == "mp3") {
                    Spacer(Modifier.height(16.dp))
                    Label(L.s(R.string.label_bitrate))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        mp3Qualities.forEach { q ->
                            val kbps = q.removeSuffix("K").toInt()
                            val size = info.duration?.let { it * kbps * 1000 / 8 }
                            Pill(
                                selected = audioQuality == q,
                                onClick = { audioQuality = q },
                                modifier = Modifier.weight(1f),
                                label = "$kbps",
                                sublabel = Fmt.bytes(size)?.let { "~$it" } ?: L.s(R.string.kbps),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToggleChip(L.s(R.string.chip_album_cover), settings.embedThumbnail, Icons.Rounded.Photo) {
                        Settings.update { s -> s.copy(embedThumbnail = it) }
                    }
                }
            }
            DownloadKind.THUMBNAIL -> {
                Text(
                    L.s(R.string.cover_info),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (mixedPlaylist) {
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.VideoLibrary, null, tint = Brand.Violet)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(L.s(R.string.whole_playlist), style = MaterialTheme.typography.titleSmall)
                    Text(
                        L.s(R.string.whole_playlist_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = wholePlaylist,
                    onCheckedChange = { wholePlaylist = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary)
                )
            }
        }

        if (canClip && kind != DownloadKind.THUMBNAIL && !wholePlaylist) {
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { editingClip = true }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.ContentCut, null, tint = Brand.Pink)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(L.s(R.string.clip_range_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        clipRange?.let { (a, b) -> "${Fmt.eta(a)} - ${Fmt.eta(b)}  (${Fmt.eta(b - a)})" } ?: L.s(R.string.clip_range_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (clipRange != null) Brand.Pink else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (clipRange != null) {
                    IconButton(onClick = { clipRange = null }) {
                        Icon(Icons.Rounded.Close, L.s(R.string.clip_remove), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    L.s(if (clipRange == null) R.string.clip_choose else R.string.clip_change),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (editingClip) {
            ClipEditorDialog(
                url = state.url,
                title = info.title,
                duration = duration,
                artwork = info.thumbnail,
                audioOnly = kind == DownloadKind.AUDIO,
                initial = clipRange,
                onDismiss = { editingClip = false },
                onConfirm = { a, b ->
                    clipRange = a to b
                    editingClip = false
                },
            )
        }

        Spacer(Modifier.height(20.dp))
        val useClip = clipRange != null && canClip && kind != DownloadKind.THUMBNAIL && !wholePlaylist
        val spec = DownloadSpec(
            kind = kind,
            height = height,
            container = container,
            audioFormat = audioFormat,
            audioQuality = audioQuality,
            playlist = info.isPlaylist || (mixedPlaylist && wholePlaylist),
            clipStart = if (useClip) clipRange!!.first else -1,
            clipEnd = if (useClip) clipRange!!.second else -1,
        )
        val sizeText = when {
            spec.playlist -> if (info.isPlaylist) L.q(R.plurals.files, info.entryCount) else L.s(R.string.whole_playlist_short)
            kind == DownloadKind.VIDEO -> Fmt.bytes(info.sizeByHeight[height])?.let { "~$it" }
            kind == DownloadKind.AUDIO && audioFormat == "mp3" ->
                info.duration?.let { Fmt.bytes(it * audioQuality.removeSuffix("K").toInt() * 1000 / 8) }?.let { "~$it" }
            else -> null
        }
        GradientButton(
            text = L.s(R.string.action_download),
            subtitle = listOfNotNull(spec.label(), sizeText).joinToString(" • "),
            icon = Icons.Rounded.Download,
            modifier = Modifier.fillMaxWidth(),
            onClick = { onDownload(spec, false) },
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { onDownload(spec, true) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(20.dp),
            ) {
                Icon(Icons.Rounded.Schedule, null)
                Spacer(Modifier.width(6.dp))
                Text(L.s(R.string.action_schedule), maxLines = 1)
            }
            if (onSubscribe != null && info.channelUrl != null && Sites.isYouTube(state.url)) {
                OutlinedButton(
                    onClick = onSubscribe,
                    enabled = !subscribed,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Icon(if (subscribed) Icons.Rounded.Check else Icons.Rounded.NotificationsActive, null)
                    Spacer(Modifier.width(6.dp))
                    Text(L.s(if (subscribed) R.string.subscribed else R.string.action_subscribe), maxLines = 1)
                }
            }
        }
        // oglądanie online na razie tylko dla YT, inne strony często chcą swoich nagłówków
        if (!info.isPlaylist && Sites.isYouTube(state.url)) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onStream,
                enabled = !state.streaming,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
            ) {
                if (state.streaming) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.PlayArrow, null)
                }
                Spacer(Modifier.width(8.dp))
                Text(L.s(R.string.stream_online))
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp, start = 2.dp)
    )
}

@Composable
private fun ToggleChip(
    label: String,
    checked: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onChange: (Boolean) -> Unit
) {
    FilterChip(
        selected = checked,
        onClick = { onChange(!checked) },
        label = { Text(label) },
        leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) },
        shape = RoundedCornerShape(12.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
            selectedLeadingIconColor = Brand.Cyan,
        ),
    )
}
