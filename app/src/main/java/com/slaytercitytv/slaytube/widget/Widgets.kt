package com.slaytercitytv.slaytube.widget

import android.content.Context
import androidx.core.net.toUri
import android.content.Intent
import android.graphics.Bitmap
import android.os.Environment
import android.os.StatFs
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.DownloadKind
import com.slaytercitytv.slaytube.data.DownloadStore
import com.slaytercitytv.slaytube.data.DownloadTask
import com.slaytercitytv.slaytube.data.SubscriptionStore
import com.slaytercitytv.slaytube.data.TaskStatus
import com.slaytercitytv.slaytube.player.withController
import com.slaytercitytv.slaytube.ui.MainActivity
import com.slaytercitytv.slaytube.ui.player.PlayerActivity
import com.slaytercitytv.slaytube.util.Fmt
import com.slaytercitytv.slaytube.util.L
import java.util.Calendar

// ------------------------------------------------------------------ wspólne

/** Stały kolor (widżety mają własny, ciemny wygląd niezależny od motywu). */
private fun fixedColor(c: Color): ColorProvider = androidx.glance.color.ColorProvider(day = c, night = c)

private val BG = fixedColor(Color(0xFF14141C))
private val CARD = fixedColor(Color(0xFF1F1F2B))
private val WHITE = fixedColor(Color.White)
private val MUTED = fixedColor(Color(0xFFA3A3B5))
private val PINK = fixedColor(Color(0xFFFF2E63))
private val VIOLET = fixedColor(Color(0xFF7C4DFF))
private val TRACK = fixedColor(Color(0xFF2E2E3C))

private fun title(size: Int = 14) = TextStyle(color = WHITE, fontSize = size.sp, fontWeight = FontWeight.Bold)
private fun body(size: Int = 12) = TextStyle(color = MUTED, fontSize = size.sp)

private fun appIntent(context: Context, tab: Int, downloads: Boolean = false) =
    Intent(context, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_TAB, tab)
        .putExtra(MainActivity.EXTRA_LIBRARY_DOWNLOADS, downloads)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

private fun urlIntent(context: Context, url: String) =
    Intent(context, MainActivity::class.java)
        .setAction(Intent.ACTION_VIEW)
        .setData(url.toUri())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

@Composable
private fun Header(text: String, icon: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
        Image(ImageProvider(icon), null, modifier = GlanceModifier.size(16.dp), colorFilter = ColorFilter.tint(PINK))
        Spacer(GlanceModifier.width(6.dp))
        Text(text, style = title(13), maxLines = 1)
    }
}

@Composable
private fun RoundButton(icon: Int, size: Int, primary: Boolean, onClick: androidx.glance.action.Action) {
    Box(
        modifier = GlanceModifier.size(size.dp).cornerRadius((size / 2).dp)
            .background(if (primary) PINK else CARD).clickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            ImageProvider(icon), null,
            modifier = GlanceModifier.size((size * 0.55f).dp),
            colorFilter = ColorFilter.tint(WHITE)
        )
    }
}

// ------------------------------------------------------------------ 1. Mini odtwarzacz

class PlayerWidget : GlanceAppWidget() {
    companion object {
        val SMALL = DpSize(250.dp, 64.dp)
        val LARGE = DpSize(250.dp, 140.dp)
    }

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val s = PlayerWidgetState.read(context)
        val art = if (s.active) PlayerWidgetState.readArtwork(context) else null
        provideContent { PlayerContent(context, s, art) }
    }

    @Composable
    private fun PlayerContent(context: Context, s: PlayerWidgetState.Snapshot, art: Bitmap?) {
        val large = LocalSize.current.height >= LARGE.height
        val open = actionStartActivity(Intent(context, PlayerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Column(
            modifier = GlanceModifier.fillMaxSize().background(BG).cornerRadius(24.dp).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
                val artSize = if (large) 72 else 44
                Box(
                    modifier = GlanceModifier.size(artSize.dp).cornerRadius(14.dp).background(VIOLET)
                        .clickable(if (s.active) open else actionStartActivity(appIntent(context, MainActivity.TAB_LIBRARY))),
                    contentAlignment = Alignment.Center,
                ) {
                    if (art != null) {
                        Image(ImageProvider(art), null, modifier = GlanceModifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Image(ImageProvider(R.drawable.ic_w_music), null, modifier = GlanceModifier.size(22.dp), colorFilter = ColorFilter.tint(WHITE))
                    }
                }
                Spacer(GlanceModifier.width(10.dp))
                Column(modifier = GlanceModifier.defaultWeight().clickable(open)) {
                    Text(
                        if (s.active) s.title.ifBlank { "SlayTube" } else L.s(R.string.widget_nothing_playing),
                        style = title(if (large) 15 else 13), maxLines = if (large) 2 else 1
                    )
                    Text(
                        if (s.active) s.artist else L.s(R.string.widget_open_library),
                        style = body(), maxLines = 1
                    )
                }
                if (!large) {
                    Controls(s, small = true)
                }
            }
            if (large) {
                Spacer(GlanceModifier.height(8.dp))
                LinearProgressIndicator(
                    progress = s.progress,
                    modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                    color = PINK,
                    backgroundColor = TRACK,
                )
                Spacer(GlanceModifier.height(2.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Text(Fmt.eta(s.position / 1000), style = body(10))
                    Spacer(GlanceModifier.defaultWeight())
                    Text(if (s.duration > 0) Fmt.eta(s.duration / 1000) else "--:--", style = body(10))
                }
                Spacer(GlanceModifier.height(4.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) { Controls(s, small = false) }
            }
        }
    }

    @Composable
    private fun Controls(s: PlayerWidgetState.Snapshot, small: Boolean) {
        val size = if (small) 34 else 42
        RoundButton(R.drawable.ic_w_prev, size, false, actionRunCallback<PlayerWidgetAction>(actionParametersOf(PlayerWidgetAction.CMD to "prev")))
        Spacer(GlanceModifier.width(6.dp))
        RoundButton(
            if (s.playing) R.drawable.ic_w_pause else R.drawable.ic_w_play, size + 6, true,
            actionRunCallback<PlayerWidgetAction>(actionParametersOf(PlayerWidgetAction.CMD to "toggle"))
        )
        Spacer(GlanceModifier.width(6.dp))
        RoundButton(R.drawable.ic_w_next, size, false, actionRunCallback<PlayerWidgetAction>(actionParametersOf(PlayerWidgetAction.CMD to "next")))
    }
}

class PlayerWidgetAction : ActionCallback {
    companion object {
        val CMD = ActionParameters.Key<String>("cmd")
    }

    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val cmd = parameters[CMD] ?: return
        runCatching {
            withController(context) { c ->
                if (c.mediaItemCount == 0) return@withController
                when (cmd) {
                    "toggle" -> if (c.isPlaying) c.pause() else {
                        if (c.playbackState == androidx.media3.common.Player.STATE_IDLE) c.prepare()
                        c.play()
                    }
                    "next" -> c.seekToNext()
                    "prev" -> c.seekToPrevious()
                }
            }
        }
    }
}

class PlayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PlayerWidget()
}

// ------------------------------------------------------------------ 2. Szybkie pobieranie

class QuickDownloadWidget : GlanceAppWidget() {
    companion object {
        val ICON = DpSize(56.dp, 56.dp)
        val WIDE = DpSize(200.dp, 56.dp)
    }

    override val sizeMode = SizeMode.Responsive(setOf(ICON, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val paste = Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_PASTE_DOWNLOAD)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        provideContent {
            val wide = LocalSize.current.width >= WIDE.width
            if (!wide) {
                Box(
                    modifier = GlanceModifier.fillMaxSize().background(PINK).cornerRadius(20.dp)
                        .clickable(actionStartActivity(paste)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(ImageProvider(R.drawable.ic_w_download), L.s(R.string.action_download),
                        modifier = GlanceModifier.size(30.dp), colorFilter = ColorFilter.tint(WHITE))
                }
            } else {
                Row(
                    modifier = GlanceModifier.fillMaxSize().background(BG).cornerRadius(28.dp).padding(6.dp)
                        .clickable(actionStartActivity(paste)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(GlanceModifier.width(8.dp))
                    Image(ImageProvider(R.drawable.ic_w_link), null, modifier = GlanceModifier.size(20.dp), colorFilter = ColorFilter.tint(PINK))
                    Spacer(GlanceModifier.width(8.dp))
                    Text(L.s(R.string.widget_paste_hint), style = body(13), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                    Box(
                        modifier = GlanceModifier.height(40.dp).cornerRadius(20.dp).background(PINK).padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(ImageProvider(R.drawable.ic_w_download), null, modifier = GlanceModifier.size(16.dp), colorFilter = ColorFilter.tint(WHITE))
                            Spacer(GlanceModifier.width(4.dp))
                            Text(L.s(R.string.action_download), style = title(13))
                        }
                    }
                }
            }
        }
    }
}

class QuickDownloadWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickDownloadWidget()
}

// ------------------------------------------------------------------ 3. Postęp pobierania

class ProgressWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val tasks = DownloadStore.tasks.value
        val active = tasks.filter { it.status.isActive || it.status == TaskStatus.SCHEDULED }
        provideContent {
            Column(
                modifier = GlanceModifier.fillMaxSize().background(BG).cornerRadius(24.dp).padding(12.dp)
                    .clickable(actionStartActivity(appIntent(context, MainActivity.TAB_LIBRARY, downloads = true))),
            ) {
                Header(L.s(R.string.widget_progress_title, active.count { it.status.isActive }), R.drawable.ic_w_download)
                Spacer(GlanceModifier.height(8.dp))
                if (active.isEmpty()) {
                    Text(L.s(R.string.widget_no_active), style = body(12))
                } else {
                    LazyColumn {
                        items(active.take(10), itemId = { it.id.hashCode().toLong() }) { t -> ProgressRow(t) }
                    }
                }
            }
        }
    }

    @Composable
    private fun ProgressRow(t: DownloadTask) {
        Column(modifier = GlanceModifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Text(t.title, style = title(12), maxLines = 1)
            Spacer(GlanceModifier.height(3.dp))
            LinearProgressIndicator(
                progress = if (t.status == TaskStatus.DOWNLOADING) t.progress else 0f,
                modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                color = PINK,
                backgroundColor = TRACK,
            )
            Spacer(GlanceModifier.height(2.dp))
            Text(t.statusText(), style = body(10), maxLines = 1)
        }
    }
}

class ProgressWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ProgressWidget()
}

// ------------------------------------------------------------------ 4. Ostatnio pobrane

class RecentWidget : GlanceAppWidget() {
    companion object {
        val FOUR = DpSize(160.dp, 160.dp)
        val SIX = DpSize(250.dp, 160.dp)
    }

    override val sizeMode = SizeMode.Responsive(setOf(FOUR, SIX))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val done = DownloadStore.tasks.value.filter { it.status == TaskStatus.DONE && it.outputs.isNotEmpty() }.take(6)
        val thumbs = done.associate { it.id to loadWidgetBitmap(context, it.thumbnail, 240, 136) }
        provideContent {
            val six = LocalSize.current.width >= SIX.width
            val cols = if (six) 3 else 2
            val list = done.take(cols * 2)
            Column(modifier = GlanceModifier.fillMaxSize().background(BG).cornerRadius(24.dp).padding(10.dp)) {
                Header(L.s(R.string.recently_downloaded), R.drawable.ic_w_music)
                Spacer(GlanceModifier.height(8.dp))
                if (list.isEmpty()) {
                    Text(L.s(R.string.widget_empty_recent), style = body(12))
                } else {
                    for (row in 0 until 2) {
                        Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                            for (col in 0 until cols) {
                                val t = list.getOrNull(row * cols + col)
                                Box(modifier = GlanceModifier.defaultWeight().fillMaxHeight().padding(3.dp)) {
                                    if (t != null) Tile(context, t, thumbs[t.id])
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Tile(context: Context, t: DownloadTask, thumb: Bitmap?) {
        val intent = if (t.spec.kind == DownloadKind.THUMBNAIL) {
            Intent(Intent.ACTION_VIEW).setDataAndType(t.outputs.first().uri.toUri(), t.outputs.first().mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        } else PlayerActivity.filesIntent(
            context,
            uris = t.outputs.map { it.uri },
            title = t.title,
            artist = t.uploader,
            artwork = t.thumbnail,
            audio = t.spec.kind == DownloadKind.AUDIO,
        )
        Box(
            modifier = GlanceModifier.fillMaxSize().cornerRadius(12.dp).background(CARD).clickable(actionStartActivity(intent)),
            contentAlignment = Alignment.BottomStart,
        ) {
            if (thumb != null) {
                Image(ImageProvider(thumb), t.title, modifier = GlanceModifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Box(
                modifier = GlanceModifier.padding(4.dp),
            ) {
                Box(
                    modifier = GlanceModifier.size(20.dp).cornerRadius(10.dp).background(PINK),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        ImageProvider(if (t.spec.kind == DownloadKind.AUDIO) R.drawable.ic_w_music else R.drawable.ic_w_play), null,
                        modifier = GlanceModifier.size(12.dp), colorFilter = ColorFilter.tint(WHITE)
                    )
                }
            }
        }
    }
}

class RecentWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RecentWidget()
}

// ------------------------------------------------------------------ 5. Nowe z subskrypcji

class FeedWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val items = SubscriptionStore.feed.value.take(6)
        val thumbs = items.associate { it.id to loadWidgetBitmap(context, it.thumbnail, 160, 90) }
        provideContent {
            Column(modifier = GlanceModifier.fillMaxSize().background(BG).cornerRadius(24.dp).padding(12.dp)) {
                Box(modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity(appIntent(context, MainActivity.TAB_NEW)))) {
                    Header(L.s(R.string.widget_feed_title), R.drawable.ic_w_play)
                }
                Spacer(GlanceModifier.height(8.dp))
                if (items.isEmpty()) {
                    Text(L.s(R.string.widget_feed_empty), style = body(12),
                        modifier = GlanceModifier.clickable(actionStartActivity(appIntent(context, MainActivity.TAB_NEW))))
                } else {
                    LazyColumn {
                        items(items, itemId = { it.id.hashCode().toLong() }) { f ->
                            Row(
                                modifier = GlanceModifier.fillMaxWidth().padding(bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(modifier = GlanceModifier.width(72.dp).height(41.dp).cornerRadius(8.dp).background(CARD)
                                    .clickable(actionStartActivity(urlIntent(context, f.url)))) {
                                    thumbs[f.id]?.let {
                                        Image(ImageProvider(it), null, modifier = GlanceModifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    }
                                }
                                Spacer(GlanceModifier.width(8.dp))
                                Column(modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(urlIntent(context, f.url)))) {
                                    Text(f.title, style = title(12), maxLines = 2)
                                    Text((if (f.isNew) "• " else "") + f.channel, style = TextStyle(color = if (f.isNew) PINK else MUTED, fontSize = 10.sp), maxLines = 1)
                                }
                                Spacer(GlanceModifier.width(6.dp))
                                RoundButton(R.drawable.ic_w_download, 32, true, actionStartActivity(urlIntent(context, f.url)))
                            }
                        }
                    }
                }
            }
        }
    }
}

class FeedWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FeedWidget()
}

// ------------------------------------------------------------------ 6. Statystyki

class StatsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val weekStart = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis > System.currentTimeMillis()) add(Calendar.WEEK_OF_YEAR, -1)
        }.timeInMillis
        val week = DownloadStore.tasks.value.filter { it.status == TaskStatus.DONE && it.finishedAt >= weekStart }
        val files = week.sumOf { it.outputs.size }
        val bytes = week.sumOf { it.totalBytes }
        val all = DownloadStore.tasks.value.filter { it.status == TaskStatus.DONE }
        val stat = runCatching { StatFs(Environment.getExternalStorageDirectory().path) }.getOrNull()
        val free = stat?.availableBytes ?: 0L
        val total = stat?.totalBytes ?: 0L
        provideContent {
            Column(
                modifier = GlanceModifier.fillMaxSize().background(BG).cornerRadius(24.dp).padding(12.dp)
                    .clickable(actionStartActivity(appIntent(context, MainActivity.TAB_LIBRARY, downloads = true))),
            ) {
                Header(L.s(R.string.widget_stats_title), R.drawable.ic_w_storage)
                Spacer(GlanceModifier.height(8.dp))
                Text(L.s(R.string.widget_stats_week, L.q(R.plurals.files, files), Fmt.bytes(bytes) ?: "0 B"), style = title(14), maxLines = 2)
                Spacer(GlanceModifier.height(4.dp))
                Text(L.s(R.string.widget_stats_all, L.q(R.plurals.files, all.sumOf { it.outputs.size }), Fmt.bytes(all.sumOf { it.totalBytes }) ?: "0 B"), style = body(11), maxLines = 1)
                Spacer(GlanceModifier.height(8.dp))
                LinearProgressIndicator(
                    progress = if (total > 0) 1f - free.toFloat() / total else 0f,
                    modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                    color = VIOLET,
                    backgroundColor = TRACK,
                )
                Spacer(GlanceModifier.height(3.dp))
                Text(L.s(R.string.widget_stats_free, Fmt.bytes(free) ?: "0 B", Fmt.bytes(total) ?: "0 B"), style = body(11), maxLines = 1)
            }
        }
    }
}

class StatsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StatsWidget()
}

/** Ten sam widżet szybkiego pobierania, ale od razu w rozmiarze 1x1 (sama ikona). */
class QuickDownloadIconWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickDownloadWidget()
}
