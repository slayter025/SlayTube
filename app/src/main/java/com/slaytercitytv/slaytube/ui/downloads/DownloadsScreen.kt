package com.slaytercitytv.slaytube.ui.downloads

import com.slaytercitytv.slaytube.sites.Sites
import android.content.ActivityNotFoundException
import com.slaytercitytv.slaytube.data.effectiveDuration
import androidx.compose.material.icons.rounded.ContentCut
import androidx.core.net.toUri
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.DownloadKind
import com.slaytercitytv.slaytube.data.DownloadStore
import com.slaytercitytv.slaytube.data.DownloadTask
import com.slaytercitytv.slaytube.data.TaskStatus
import com.slaytercitytv.slaytube.download.DownloadScheduler
import com.slaytercitytv.slaytube.download.DownloadService
import com.slaytercitytv.slaytube.download.MediaSaver
import com.slaytercitytv.slaytube.ui.MainViewModel
import com.slaytercitytv.slaytube.ui.components.GradientIcon
import com.slaytercitytv.slaytube.ui.components.GradientProgress
import com.slaytercitytv.slaytube.ui.components.Pill
import com.slaytercitytv.slaytube.ui.components.SectionTitle
import com.slaytercitytv.slaytube.ui.components.Thumbnail
import com.slaytercitytv.slaytube.ui.player.PlayerActivity
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.util.ErrorLogs
import com.slaytercitytv.slaytube.util.Fmt
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.ReportRequest

@Composable
fun DownloadsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val tasks by DownloadStore.tasks.collectAsStateWithLifecycle()
    val active = tasks.filter { it.status.isActive }
    val failed = tasks.filter { it.status == TaskStatus.FAILED || it.status == TaskStatus.CANCELED }
    val done = tasks.filter { it.status == TaskStatus.DONE }
    val scheduled = tasks.filter { it.status == TaskStatus.SCHEDULED }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var toDelete by remember { mutableStateOf<DownloadTask?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val shown = done.filter {
        when (filter) {
            1 -> it.spec.kind == DownloadKind.VIDEO
            2 -> it.spec.kind == DownloadKind.AUDIO
            3 -> it.spec.kind == DownloadKind.THUMBNAIL
            else -> true
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(L.s(R.string.downloads_title), style = MaterialTheme.typography.headlineMedium)
                    val total = done.sumOf { it.totalBytes }
                    Text(
                        L.q(R.plurals.files, done.sumOf { it.outputs.size }) + (Fmt.bytes(total)?.let { " • $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (done.isNotEmpty() || failed.isNotEmpty()) {
                    IconButton(onClick = { confirmClear = true }) {
                        Icon(Icons.Rounded.DeleteSweep, L.s(R.string.cd_clear_list))
                    }
                }
            }
        }

        if (active.isNotEmpty()) {
            item(key = "active_t") { SectionTitle(L.s(R.string.section_in_progress, active.size)) }
            items(active, key = { it.id }) { t ->
                ActiveCard(t, onCancel = { DownloadService.cancel(context, t.id) })
            }
        }

        if (scheduled.isNotEmpty()) {
            item(key = "sched_t") { SectionTitle(L.s(R.string.scheduled_section, scheduled.size)) }
            items(scheduled, key = { it.id }) { t ->
                ScheduledCard(
                    t,
                    onStartNow = { DownloadScheduler.startNow(context, t.id) },
                    onRemove = {
                        DownloadStore.remove(t.id)
                        DownloadScheduler.enqueueWork(context)
                    },
                )
            }
        }

        if (failed.isNotEmpty()) {
            item(key = "failed_t") {
                SectionTitle(L.s(R.string.failed)) {
                    TextButton(onClick = { DownloadStore.clearFailed() }) { Text(L.s(R.string.cd_clear)) }
                }
            }
            items(failed, key = { it.id }) { t ->
                FailedCard(
                    t,
                    onRetry = { vm.retry(t) },
                    onRemove = { DownloadStore.remove(t.id) },
                    onReport = {
                        vm.report = ReportRequest(
                            ReportRequest.Kind.DOWNLOAD,
                            error = t.message,
                            url = t.url,
                            format = t.spec.label(),
                            log = ErrorLogs.read(context, t.id),
                            time = t.finishedAt.takeIf { it > 0 } ?: t.createdAt,
                        )
                    },
                )
            }
        }

        if (done.isNotEmpty()) {
            item(key = "filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val labels = listOf(L.s(R.string.filter_all), L.s(R.string.filter_video), L.s(R.string.filter_music), L.s(R.string.filter_covers))
                    items(labels.size) { i ->
                        Pill(filter == i, { filter = i }, label = labels[i])
                    }
                }
            }
            items(shown, key = { it.id }) { t ->
                DoneCard(
                    t,
                    onPlay = { play(context, t) },
                    onShare = { share(context, t) },
                    onOpenExternal = { openExternal(context, t) },
                    onSource = { if (t.url.isNotBlank()) vm.browserRequest = t.url },
                    onDelete = { toDelete = t },
                    onRemove = { DownloadStore.remove(t.id) },
                )
            }
        }

        if (active.isEmpty() && done.isEmpty() && failed.isEmpty() && scheduled.isEmpty()) {
            item(key = "empty") { EmptyState(onExplore = { vm.tab = 0 }) }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(L.s(R.string.clear_list_title)) },
            text = { Text(L.s(R.string.clear_list_text)) },
            confirmButton = {
                TextButton(onClick = {
                    DownloadStore.clearFinished()
                    confirmClear = false
                }) { Text(L.s(R.string.clear_list_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(L.s(R.string.cancel)) } },
        )
    }

    toDelete?.let { t ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(L.s(R.string.delete_title)) },
            text = {
                Text(
                    if (t.outputs.size > 1) L.s(R.string.delete_text_multi, t.title, t.outputs.size)
                    else L.s(R.string.delete_text, t.title)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    MediaSaver.delete(context, t.outputs)
                    DownloadStore.remove(t.id)
                    toDelete = null
                    vm.toast(L.s(R.string.deleted))
                }) { Text(L.s(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(L.s(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ScheduledCard(t: DownloadTask, onStartNow: () -> Unit, onRemove: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        t.spec.label() + " • " + t.statusText(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onRemove) { Text(L.s(R.string.cancel)) }
                TextButton(onClick = onStartNow) { Text(L.s(R.string.download_now)) }
            }
        }
    }
}

private fun kindIcon(kind: DownloadKind) = when (kind) {
    DownloadKind.VIDEO -> Icons.Rounded.Movie
    DownloadKind.AUDIO -> Icons.Rounded.MusicNote
    DownloadKind.THUMBNAIL -> Icons.Rounded.Image
}

@Composable
private fun ActiveCard(t: DownloadTask, onCancel: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Thumbnail(t.thumbnail, Modifier.width(112.dp), corner = 14.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(kindIcon(t.spec.kind), null, Modifier.size(14.dp), tint = Brand.Pink)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            t.spec.label() + (t.totalSize?.let { " • $it" } ?: ""),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, L.s(R.string.cancel)) }
            }
            Spacer(Modifier.height(10.dp))
            GradientProgress(
                if (t.status == TaskStatus.DOWNLOADING && t.progress > 0f) t.progress else null,
                height = 6.dp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                t.statusText(),
                style = MaterialTheme.typography.labelMedium,
                color = if (t.status == TaskStatus.DOWNLOADING) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FailedCard(t: DownloadTask, onRetry: () -> Unit, onRemove: () -> Unit, onReport: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumbnail(t.thumbnail, Modifier.width(88.dp), corner = 12.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    t.statusText(),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (t.status == TaskStatus.FAILED) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
            }
            if (t.status == TaskStatus.FAILED) {
                IconButton(onClick = onReport) { Icon(Icons.Rounded.BugReport, L.s(R.string.report_this), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            IconButton(onClick = onRetry) { Icon(Icons.Rounded.Refresh, L.s(R.string.cd_retry), tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = onRemove) { Icon(Icons.Rounded.RemoveCircleOutline, L.s(R.string.remove_from_list)) }
        }
    }
}

@Composable
private fun DoneCard(
    t: DownloadTask,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onSource: () -> Unit,
    onDelete: () -> Unit,
    onRemove: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onPlay)
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                Thumbnail(t.thumbnail, Modifier.width(120.dp), duration = Fmt.duration(t.effectiveDuration), corner = 14.dp)
                if (t.spec.hasClip) ClipBadge(Modifier.align(Alignment.TopEnd).padding(6.dp))
                Box(
                    Modifier
                        .padding(6.dp)
                        .size(24.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Brand.gradient),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(kindIcon(t.spec.kind), null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                val meta = listOfNotNull(
                    t.spec.label(),
                    if (t.outputs.size > 1) L.q(R.plurals.files, t.outputs.size) else null,
                    Fmt.bytes(t.totalBytes),
                ).joinToString(" • ")
                Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // autor + źródło (dla YT samo źródło pomijam)
                listOfNotNull(t.uploader, Sites.badge(t.url)).joinToString(" • ").ifEmpty { null }?.let {
                    Text(
                        it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FilledIconButton(
                    onClick = onPlay,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) { Icon(Icons.Rounded.PlayArrow, L.s(R.string.cd_play), tint = Color.White) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, L.s(R.string.cd_more)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(L.s(R.string.share)) }, leadingIcon = { Icon(Icons.Rounded.Share, null) },
                            onClick = { menu = false; onShare() })
                        DropdownMenuItem(
                            text = { Text(L.s(R.string.open_with_app)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                            onClick = { menu = false; onOpenExternal() })
                        DropdownMenuItem(
                            text = { Text(L.s(R.string.show_source)) }, leadingIcon = { Icon(Icons.Rounded.Public, null) },
                            onClick = { menu = false; onSource() })
                        DropdownMenuItem(
                            text = { Text(L.s(R.string.remove_from_list)) },
                            leadingIcon = { Icon(Icons.Rounded.RemoveCircleOutline, null) },
                            onClick = { menu = false; onRemove() })
                        DropdownMenuItem(
                            text = { Text(L.s(R.string.delete_file), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; onDelete() })
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onExplore: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GradientIcon(Icons.Rounded.Download, size = 84.dp)
        Spacer(Modifier.height(18.dp))
        Text(L.s(R.string.empty_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            L.s(R.string.empty_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onExplore) { Text(L.s(R.string.empty_action)) }
    }
}

private fun play(context: Context, t: DownloadTask) {
    if (t.outputs.isEmpty()) return
    if (t.spec.kind == DownloadKind.THUMBNAIL) {
        context.startActivity(
            com.slaytercitytv.slaytube.ui.viewer.ImageViewerActivity.intent(context, t.outputs.map { it.uri }, t.outputs.map { it.mime }, t.title)
        )
        return
    }
    PlayerActivity.startFiles(
        context,
        uris = t.outputs.map { it.uri },
        title = t.title,
        artist = t.uploader,
        artwork = t.thumbnail,
        audio = t.spec.kind == DownloadKind.AUDIO,
        names = t.outputs.map { f -> f.name.substringBeforeLast('.').replace(Regex("""\s*\[[\w-]{6,}]$"""), "") },
    )
}

private fun openExternal(context: Context, t: DownloadTask) {
    val f = t.outputs.firstOrNull() ?: return
    val i = Intent(Intent.ACTION_VIEW)
        .setDataAndType(f.uri.toUri(), f.mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(Intent.createChooser(i, L.s(R.string.open_with)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    }
}

private fun share(context: Context, t: DownloadTask) {
    if (t.outputs.isEmpty()) return
    val i = if (t.outputs.size == 1) {
        Intent(Intent.ACTION_SEND)
            .setType(t.outputs[0].mime)
            .putExtra(Intent.EXTRA_STREAM, t.outputs[0].uri.toUri())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE)
            .setType("*/*")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(t.outputs.map { it.uri.toUri() }))
    }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(i, L.s(R.string.share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** nożyczki = wycięty fragment */
@Composable
fun ClipBadge(modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 24.dp) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.65f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.ContentCut, L.s(R.string.clip_badge), tint = Color.White, modifier = Modifier.size(size * 0.62f))
    }
}
