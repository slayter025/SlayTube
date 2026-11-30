package com.slaytercitytv.slaytube.ui.sheet

import android.view.ViewGroup
import com.slaytercitytv.slaytube.ui.theme.SlayTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import kotlin.time.Duration.Companion.milliseconds
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.automirrored.rounded.LastPage
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.engine.YtDlp
import com.slaytercitytv.slaytube.ui.components.GradientButton
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.util.Fmt
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.cleanError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.roundToLong

/**
 * Pełnoekranowy edytor fragmentu: podgląd filmu lub muzyki, oś czasu z dwoma uchwytami
 * i odtworzenie samego fragmentu przed zatwierdzeniem. Okno nie przewija się,
 * więc przesuwanie uchwytów nigdy nie rusza strony.
 */
@OptIn(UnstableApi::class)
@Composable
fun ClipEditorDialog(
    url: String,
    title: String,
    duration: Long,
    artwork: String?,
    audioOnly: Boolean,
    initial: Pair<Long, Long>?,
    onDismiss: () -> Unit,
    onConfirm: (Long, Long) -> Unit,
) {
    val context = LocalContext.current
    val total = duration.coerceAtLeast(2).toFloat()
    var start by remember { mutableFloatStateOf(initial?.first?.toFloat() ?: 0f) }
    var end by remember { mutableFloatStateOf(initial?.second?.toFloat() ?: minOf(total, 30f).coerceAtLeast(1f)) }
    var position by remember { mutableFloatStateOf(start) }
    var playing by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var buffering by remember { mutableStateOf(false) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }
    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
            }

            override fun onPlayerError(e: PlaybackException) {
                error = e.errorCodeName
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // Wczytanie strumienia do podglądu
    LaunchedEffect(url) {
        try {
            val st = YtDlp.streamInfo(url)
            val http = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .apply { st.userAgent?.let { setUserAgent(it) } }
            val factory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http))
            val video = factory.createMediaSource(MediaItem.fromUri(st.video))
            val source = st.audio?.let { MergingMediaSource(video, factory.createMediaSource(MediaItem.fromUri(it))) } ?: video
            player.setMediaSource(source)
            player.prepare()
            player.seekTo((start * 1000).toLong())
            loading = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            loading = false
            error = cleanError(e)
        }
    }

    // Śledzenie pozycji i zatrzymanie na końcu fragmentu
    LaunchedEffect(Unit) {
        while (true) {
            val p = player.currentPosition / 1000f
            if (!loading) position = p
            // Odtwarzanie nigdy nie wychodzi poza zaznaczony fragment
            if (player.isPlaying && (p >= end || p < start - 0.5f)) {
                if (p >= end) player.pause()
                player.seekTo((start * 1000).toLong())
                position = start
                if (p >= end) previewing = false
            }
            delay(80.milliseconds)
        }
    }

    fun seek(sec: Float) {
        val s = sec.coerceIn(0f, total)
        position = s
        player.seekTo((s * 1000).toLong())
    }

    fun setStart(v: Float) {
        start = v.coerceIn(0f, end - 1f)
        previewing = false
        player.pause()
        seek(start)
    }

    fun setEnd(v: Float) {
        end = v.coerceIn(start + 1f, total)
        previewing = false
        player.pause()
        seek(end)
    }

    fun playFragment() {
        if (previewing && playing) {
            player.pause()
            previewing = false
            return
        }
        seek(start)
        previewing = true
        player.play()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // Edytor ma zawsze ciemny wygląd, niezależnie od motywu aplikacji
        SlayTheme(forceDark = true) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF120E22), Brand.Bg)))
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                // Nagłówek
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, L.s(R.string.cancel)) }
                    Column(Modifier.weight(1f)) {
                        Text(L.s(R.string.clip_range_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(Icons.Rounded.ContentCut, null, tint = Brand.Pink, modifier = Modifier.padding(end = 8.dp))
                }
                Spacer(Modifier.height(12.dp))

                // Podgląd
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black)
                        .border(1.dp, Brush.linearGradient(listOf(Brand.Pink.copy(alpha = 0.6f), Brand.Violet.copy(alpha = 0.6f))), RoundedCornerShape(20.dp))
                        .pointerInput(Unit) {
                            detectTapGestures {
                                if (loading || error != null) return@detectTapGestures
                                if (player.isPlaying) {
                                    player.pause()
                                } else {
                                    val p = player.currentPosition / 1000f
                                    if (p < start || p >= end - 0.2f) player.seekTo((start * 1000).toLong())
                                    previewing = true
                                    player.play()
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (audioOnly) {
                        AsyncImage(
                            model = artwork,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    this.player = player
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    when {
                        loading -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Brand.Pink, strokeWidth = 3.dp)
                            Spacer(Modifier.height(10.dp))
                            Text(L.s(R.string.clip_loading), style = MaterialTheme.typography.bodySmall, color = Color.White)
                        }
                        error != null -> Text(
                            L.s(R.string.clip_preview_error, error ?: ""),
                            Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                        )
                        buffering -> CircularProgressIndicator(color = Brand.Pink, strokeWidth = 3.dp)
                        else -> if (!playing) {
                            Box(
                                Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(36.dp), tint = Color.White) }
                        }
                    }
                    // Aktualny czas w rogu
                    Text(
                        Fmt.eta(position.toLong()),
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                    )
                }

                Spacer(Modifier.height(18.dp))

                // Oś czasu: zaznaczony fragment + głowica odtwarzania, dotknięcie przewija
                Timeline(
                    start = start / total,
                    end = end / total,
                    position = (position / total).coerceIn(0f, 1f),
                    onSeek = { f -> seek((f * total).coerceIn(start, (end - 0.3f).coerceAtLeast(start))) },
                )
                RangeSlider(
                    value = start..end,
                    onValueChange = { r ->
                        val movedStart = r.start != start
                        if (movedStart) setStart(r.start) else setEnd(r.endInclusive)
                    },
                    valueRange = 0f..total,
                    colors = SliderDefaults.colors(
                        thumbColor = Brand.Pink,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                )
                Row {
                    Text(Fmt.eta(0), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Text(Fmt.eta(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Spacer(Modifier.height(14.dp))

                // Dokładne ustawianie początku i końca
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EdgeCard(
                        label = L.s(R.string.clip_start),
                        value = start,
                        modifier = Modifier.weight(1f),
                        onMinus = { setStart(start - 1f) },
                        onPlus = { setStart(start + 1f) },
                        onHere = { setStart(position) },
                        hereIcon = Icons.Rounded.FirstPage,
                    )
                    EdgeCard(
                        label = L.s(R.string.clip_end),
                        value = end,
                        modifier = Modifier.weight(1f),
                        onMinus = { setEnd(end - 1f) },
                        onPlus = { setEnd(end + 1f) },
                        onHere = { setEnd(position) },
                        hereIcon = Icons.AutoMirrored.Rounded.LastPage,
                    )
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    L.s(R.string.clip_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.weight(1f))

                OutlinedButton(
                    onClick = { playFragment() },
                    enabled = !loading && error == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Icon(if (previewing && playing) Icons.Rounded.Pause else Icons.Rounded.Replay, null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        L.s(if (previewing && playing) R.string.clip_stop else R.string.clip_play_fragment) +
                            "  (${Fmt.eta((end - start).roundToLong())})"
                    )
                }
                Spacer(Modifier.height(10.dp))
                GradientButton(
                    text = L.s(R.string.clip_confirm),
                    subtitle = "${Fmt.eta(start.roundToLong())} - ${Fmt.eta(end.roundToLong())}",
                    icon = Icons.Rounded.ContentCut,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    player.pause()
                    onConfirm(start.roundToLong(), end.roundToLong().coerceAtLeast(start.roundToLong() + 1))
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        }
        }
    }
}

@Composable
private fun Timeline(start: Float, end: Float, position: Float, onSeek: (Float) -> Unit) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    androidx.compose.foundation.Canvas(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { o -> onSeek((o.x / size.width).coerceIn(0f, 1f)) }
            }
    ) {
        val h = size.height
        val barH = 14.dp.toPx()
        val top = (h - barH) / 2
        val r = CornerRadius(barH / 2, barH / 2)
        drawRoundRect(track, Offset(0f, top), Size(size.width, barH), r)
        val x0 = start * size.width
        val x1 = end * size.width
        drawRoundRect(
            Brush.horizontalGradient(listOf(Brand.Red, Brand.Pink, Brand.Violet), startX = x0, endX = x1),
            Offset(x0, top),
            Size((x1 - x0).coerceAtLeast(2f), barH),
            r,
        )
        // Głowica
        val px = position * size.width
        drawRoundRect(Color.White, Offset(px - 1.5.dp.toPx(), 0f), Size(3.dp.toPx(), h), CornerRadius(2f, 2f))
        drawCircle(Color.White, 4.dp.toPx(), Offset(px, 2.dp.toPx()))
    }
}

@Composable
private fun EdgeCard(
    label: String,
    value: Float,
    modifier: Modifier,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onHere: () -> Unit,
    hereIcon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    Surface(modifier, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Brand.Cyan, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMinus, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "-1 s")
                }
                Text(Fmt.eta(value.roundToLong()), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                IconButton(onClick = onPlus, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "+1 s")
                }
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onHere)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(hereIcon, null, Modifier.size(16.dp), tint = Brand.Pink)
                Spacer(Modifier.width(4.dp))
                Text(L.s(R.string.clip_here), style = MaterialTheme.typography.labelMedium, color = Brand.Pink)
            }
        }
    }
}
