@file:OptIn(ExperimentalLayoutApi::class)

package com.slaytercitytv.slaytube.ui.player

import android.graphics.BitmapFactory
import kotlin.time.Duration.Companion.milliseconds
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.player.PlaybackService
import com.slaytercitytv.slaytube.player.SleepTimer
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.util.L
import kotlinx.coroutines.delay
import java.util.Locale

/** Miejsce zajęte przez paski systemowe i wcięcie aparatu, nawet gdy paski są ukryte. */
private val safeAll: WindowInsets
    @Composable get() = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
private val safeTop: WindowInsets
    @Composable get() = safeAll.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
private val safeBottom: WindowInsets
    @Composable get() = safeAll.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)

/** Stan odtwarzacza do wyświetlenia, odświeżany z kontrolera. */
@Stable
class PlayerUiState {
    var isPlaying by mutableStateOf(false)
    var buffering by mutableStateOf(false)
    var ended by mutableStateOf(false)
    var duration by mutableLongStateOf(0L)
    var position by mutableLongStateOf(0L)
    var buffered by mutableLongStateOf(0L)
    var title by mutableStateOf("")
    var artist by mutableStateOf<String?>(null)
    var artworkUri by mutableStateOf<String?>(null)
    var artwork by mutableStateOf<ImageBitmap?>(null)
    var videoWidth by mutableIntStateOf(0)
    var videoHeight by mutableIntStateOf(0)
    var speed by mutableFloatStateOf(1f)
    var hasPrevious by mutableStateOf(false)
    var hasNext by mutableStateOf(false)
    var audioFlag by mutableStateOf<Boolean?>(null)
    var ready by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var shuffle by mutableStateOf(false)
    var repeatMode by mutableIntStateOf(Player.REPEAT_MODE_OFF)
    var itemCount by mutableIntStateOf(0)
    var currentIndex by mutableIntStateOf(0)

    val isAudio: Boolean get() = audioFlag ?: (ready && videoWidth == 0)

    private var artworkKey: Int = 0

    fun update(p: Player) {
        isPlaying = p.isPlaying
        buffering = p.playbackState == Player.STATE_BUFFERING
        ended = p.playbackState == Player.STATE_ENDED
        ready = p.playbackState == Player.STATE_READY || ready
        duration = p.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        position = p.currentPosition.coerceAtLeast(0)
        buffered = p.bufferedPosition.coerceAtLeast(0)
        val m = p.mediaMetadata
        title = m.title?.toString().orEmpty()
        artist = m.artist?.toString()
        artworkUri = m.artworkUri?.toString()
        val data = m.artworkData
        val key = data?.contentHashCode() ?: 0
        if (key != artworkKey) {
            artworkKey = key
            artwork = data?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() }
        }
        videoWidth = p.videoSize.width
        videoHeight = p.videoSize.height
        speed = p.playbackParameters.speed
        hasPrevious = p.hasPreviousMediaItem()
        hasNext = p.hasNextMediaItem()
        shuffle = p.shuffleModeEnabled
        repeatMode = p.repeatMode
        itemCount = p.mediaItemCount
        currentIndex = p.currentMediaItemIndex
        val extras = p.currentMediaItem?.mediaMetadata?.extras
        audioFlag = if (extras != null && extras.containsKey(PlaybackService.EXTRA_IS_AUDIO))
            extras.getBoolean(PlaybackService.EXTRA_IS_AUDIO) else null
    }
}

@Composable
fun PlayerScreen(
    player: Player?,
    inPip: Boolean,
    pipAvailable: Boolean,
    onClose: () -> Unit,
    onPip: () -> Unit,
    onRotate: () -> Unit,
) {
    val state = remember { PlayerUiState() }

    DisposableEffect(player) {
        if (player == null) return@DisposableEffect onDispose { }
        state.update(player)
        val l = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) = state.update(p)
            override fun onPlayerError(error: PlaybackException) {
                state.error = L.s(R.string.player_error, error.errorCodeName)
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    LaunchedEffect(player) {
        while (player != null) {
            state.position = player.currentPosition.coerceAtLeast(0)
            state.buffered = player.bufferedPosition.coerceAtLeast(0)
            delay(250.milliseconds)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (player == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = Brand.Pink)
        } else if (state.isAudio) {
            AudioPlayer(player, state, onClose)
        } else {
            VideoPlayer(player, state, inPip, pipAvailable, onClose, onPip, onRotate)
        }
    }
}

// ------------------------------------------------------------------ WIDEO

@Composable
private fun VideoPlayer(
    player: Player,
    state: PlayerUiState,
    inPip: Boolean,
    pipAvailable: Boolean,
    onClose: () -> Unit,
    onPip: () -> Unit,
    onRotate: () -> Unit,
) {
    var zoom by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val portrait = maxHeight > maxWidth
        if (portrait && !inPip) {
            VideoPortrait(player, state, pipAvailable, onClose, onPip, onRotate)
        } else {
            VideoFullscreen(player, state, inPip, pipAvailable, zoom, { zoom = !zoom }, onClose, onPip, onRotate)
        }
    }
}

/** Sam obraz filmu z warstwą gestów (stuknięcie, podwójne stuknięcie przewija o 10 s). */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoSurface(
    player: Player,
    state: PlayerUiState,
    zoom: Boolean,
    gestures: Boolean,
    onTap: () -> Unit,
    onInteract: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var seekFlash by remember { mutableIntStateOf(0) }
    var seekFlashTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(seekFlashTick) {
        if (seekFlash != 0) {
            delay(650.milliseconds)
            seekFlash = 0
        }
    }
    BoxWithConstraints(modifier) {
        val half = constraints.maxWidth / 2f
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setKeepContentOnPlayerReset(true)
                    keepScreenOn = true
                    this.player = player
                }
            },
            update = { v ->
                if (v.player !== player) v.player = player
                v.resizeMode = if (zoom) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
            },
            onRelease = { v -> v.player = null },
            modifier = Modifier.fillMaxSize(),
        )
        if (gestures) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(player, half) {
                        detectTapGestures(
                            onTap = { onTap() },
                            onDoubleTap = { offset ->
                                if (offset.x < half) {
                                    player.seekBack(); seekFlash = -1
                                } else {
                                    player.seekForward(); seekFlash = 1
                                }
                                seekFlashTick++
                                onInteract()
                            },
                        )
                    }
            )
            SeekFlash(seekFlash, Modifier.align(if (seekFlash < 0) Alignment.CenterStart else Alignment.CenterEnd))
            if (state.buffering) {
                CircularProgressIndicator(
                    Modifier
                        .align(Alignment.Center)
                        .size(52.dp),
                    color = Brand.Pink, strokeWidth = 3.dp
                )
            }
        }
    }
}

/** Pionowo: film w świecącej karcie na rozmytym tle, pod nim tytuł i pełne sterowanie. */
@Composable
private fun VideoPortrait(
    player: Player,
    state: PlayerUiState,
    pipAvailable: Boolean,
    onClose: () -> Unit,
    onPip: () -> Unit,
    onRotate: () -> Unit,
) {
    val art: Any? = state.artwork ?: state.artworkUri
    val ratio = if (state.videoWidth > 0 && state.videoHeight > 0)
        (state.videoWidth.toFloat() / state.videoHeight).coerceIn(0.56f, 2.4f) else 16f / 9f
    val glow = rememberInfiniteTransition(label = "glow")
    val glowAlpha by glow.animateFloat(
        0.35f, 0.75f,
        infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "glowA"
    )
    var showQueue by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        if (art != null) {
            ArtImage(
                art,
                Modifier
                    .fillMaxSize()
                    .scale(1.4f)
                    .blur(80.dp)
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.6f), Brand.Bg.copy(alpha = 0.88f), Brand.Bg)
                    )
                )
        )
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(safeAll)
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.KeyboardArrowDown, L.s(R.string.cd_back), tint = Color.White, modifier = Modifier.size(32.dp))
                }
                Text(
                    L.s(R.string.now_watching).uppercase(Locale.getDefault()),
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                SleepButton { }
                SpeedButton(player, state.speed) { }
            }

            Spacer(Modifier.height(10.dp))

            // Karta z filmem: neonowa ramka i pulsująca poświata (pionowe filmy dopasowane do wysokości)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
            Box(
                Modifier
                    .aspectRatio(ratio, matchHeightConstraintsFirst = ratio < 1.2f)
                    .drawBehind {
                        drawRoundRect(
                            Brush.radialGradient(
                                listOf(Brand.Violet.copy(alpha = glowAlpha * 0.6f), Color.Transparent),
                                center = center,
                                radius = size.maxDimension * 0.75f,
                            ),
                            topLeft = androidx.compose.ui.geometry.Offset(-40f, -40f),
                            size = androidx.compose.ui.geometry.Size(size.width + 80f, size.height + 80f),
                        )
                    }
                    .shadow(28.dp, RoundedCornerShape(24.dp), ambientColor = Brand.Red, spotColor = Brand.Violet)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black)
                    .border(
                        1.5.dp,
                        Brush.linearGradient(listOf(Brand.Pink.copy(alpha = glowAlpha), Brand.Violet.copy(alpha = glowAlpha), Brand.Cyan.copy(alpha = glowAlpha * 0.8f))),
                        RoundedCornerShape(24.dp)
                    ),
            ) {
                VideoSurface(
                    player, state, zoom = false, gestures = true,
                    onTap = { togglePlay(player, state) },
                    onInteract = { },
                    modifier = Modifier.fillMaxSize(),
                )
                // Pełny ekran
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .clickable { onRotate() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Fullscreen, L.s(R.string.cd_rotate), tint = Color.White, modifier = Modifier.size(22.dp)) }
            }
            }

            Spacer(Modifier.height(14.dp))

            Text(
                state.title, color = Color.White, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            Text(
                state.artist ?: "SlayTube", color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            SeekBar(player, state) { }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundIcon(Icons.Rounded.SkipPrevious, L.s(R.string.cd_previous), 50.dp, enabled = true) {
                    if (state.hasPrevious && player.currentPosition < 3000) player.seekToPreviousMediaItem()
                    else player.seekTo(0)
                }
                RoundIcon(Icons.Rounded.Replay10, L.s(R.string.pip_rewind), 50.dp) { player.seekBack() }
                PlayButton(state, 80.dp) { togglePlay(player, state) }
                RoundIcon(Icons.Rounded.Forward10, L.s(R.string.pip_forward), 50.dp) { player.seekForward() }
                RoundIcon(Icons.Rounded.SkipNext, L.s(R.string.cd_next), 50.dp, enabled = state.hasNext) {
                    player.seekToNextMediaItem()
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.07f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.itemCount > 1) {
                    IconButton(onClick = { player.shuffleModeEnabled = !player.shuffleModeEnabled }) {
                        Icon(Icons.Rounded.Shuffle, L.s(R.string.shuffle), tint = if (state.shuffle) Brand.Pink else Color.White.copy(alpha = 0.75f))
                    }
                }
                IconButton(onClick = {
                    player.repeatMode = when (player.repeatMode) {
                        Player.REPEAT_MODE_OFF -> if (state.itemCount > 1) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_ONE
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }) {
                    Icon(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        L.s(R.string.repeat),
                        tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) Brand.Pink else Color.White.copy(alpha = 0.75f)
                    )
                }
                if (state.itemCount > 1) {
                    IconButton(onClick = { showQueue = true }) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, L.s(R.string.queue), tint = Color.White.copy(alpha = 0.85f))
                    }
                }
                if (pipAvailable) {
                    IconButton(onClick = onPip) {
                        Icon(Icons.Rounded.PictureInPictureAlt, L.s(R.string.cd_pip), tint = Color.White.copy(alpha = 0.85f))
                    }
                }
                IconButton(onClick = onRotate) {
                    Icon(Icons.Rounded.ScreenRotation, L.s(R.string.cd_rotate), tint = Color.White.copy(alpha = 0.85f))
                }
            }
            if (showQueue) QueueSheet(player, state) { showQueue = false }
            Spacer(Modifier.height(16.dp))
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Poziomo / pełny ekran: film na całą szerokość, sterowanie w półprzezroczystych "szklanych" panelach. */
@Composable
private fun VideoFullscreen(
    player: Player,
    state: PlayerUiState,
    inPip: Boolean,
    pipAvailable: Boolean,
    zoom: Boolean,
    onZoom: () -> Unit,
    onClose: () -> Unit,
    onPip: () -> Unit,
    onRotate: () -> Unit,
) {
    var controls by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    LaunchedEffect(controls, state.isPlaying, interaction) {
        if (controls && state.isPlaying) {
            delay(3500.milliseconds)
            controls = false
        }
    }
    val glass = Color(0xFF0E0C18).copy(alpha = 0.55f)
    val glassBorder = Color.White.copy(alpha = 0.10f)

    Box(Modifier.fillMaxSize()) {
        VideoSurface(
            player, state, zoom = zoom && !inPip, gestures = !inPip,
            onTap = { controls = !controls; interaction++ },
            onInteract = { interaction++ },
            modifier = Modifier.fillMaxSize(),
        )
        if (inPip) return@Box

        AnimatedVisibility(
            visible = controls || !state.isPlaying,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(250)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.6f),
                                0.22f to Color.Transparent,
                                0.7f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.75f),
                            )
                        )
                )
                // Góra: tytuł w szklanej pigułce i przyciski
                Row(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(safeTop)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(glass)
                            .border(1.dp, glassBorder, RoundedCornerShape(50))
                            .padding(end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Rounded.KeyboardArrowDown, L.s(R.string.cd_back), tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        Box(
                            Modifier
                                .size(width = 3.dp, height = 26.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Brand.gradient)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                state.title, color = Color.White, style = MaterialTheme.typography.titleSmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            state.artist?.let {
                                Text(
                                    it, color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(glass)
                            .border(1.dp, glassBorder, RoundedCornerShape(50)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SleepButton { interaction++ }
                        SpeedButton(player, state.speed) { interaction++ }
                    }
                }

                // Środek
                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    if (state.hasPrevious) {
                        RoundIcon(Icons.Rounded.SkipPrevious, L.s(R.string.cd_previous), 50.dp) {
                            player.seekToPreviousMediaItem(); interaction++
                        }
                    }
                    RoundIcon(Icons.Rounded.Replay10, L.s(R.string.pip_rewind), 56.dp) {
                        player.seekBack(); interaction++
                    }
                    PlayButton(state, 78.dp) {
                        togglePlay(player, state); interaction++
                    }
                    RoundIcon(Icons.Rounded.Forward10, L.s(R.string.pip_forward), 56.dp) {
                        player.seekForward(); interaction++
                    }
                    if (state.hasNext) {
                        RoundIcon(Icons.Rounded.SkipNext, L.s(R.string.cd_next), 50.dp) {
                            player.seekToNextMediaItem(); interaction++
                        }
                    }
                }

                // Dół: szklany panel z osią czasu i przyciskami
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(safeBottom)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(glass)
                        .border(1.dp, glassBorder, RoundedCornerShape(22.dp))
                        .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { SeekBar(player, state) { interaction++ } }
                        Spacer(Modifier.width(4.dp))
                        IconButton(onClick = { onZoom(); interaction++ }) {
                            Icon(
                                Icons.Rounded.AspectRatio,
                                L.s(if (zoom) R.string.cd_fit else R.string.cd_zoom),
                                tint = if (zoom) Brand.Pink else Color.White
                            )
                        }
                        if (pipAvailable) {
                            IconButton(onClick = onPip) {
                                Icon(Icons.Rounded.PictureInPictureAlt, L.s(R.string.cd_pip), tint = Color.White)
                            }
                        }
                        IconButton(onClick = { onRotate(); interaction++ }) {
                            Icon(Icons.Rounded.FullscreenExit, L.s(R.string.cd_rotate), tint = Color.White)
                        }
                    }
                }
            }
        }

        state.error?.let {
            Text(
                it, color = Color.White, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 110.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun SeekFlash(direction: Int, modifier: Modifier) {
    AnimatedVisibility(
        visible = direction != 0,
        enter = fadeIn(tween(100)),
        exit = fadeOut(tween(300)),
        modifier = modifier,
    ) {
        Box(
            Modifier
                .padding(horizontal = 40.dp)
                .size(110.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    if (direction < 0) Icons.Rounded.Replay10 else Icons.Rounded.Forward10, null,
                    tint = Color.White, modifier = Modifier.size(40.dp)
                )
                Text(L.s(R.string.seconds_10), color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

// ------------------------------------------------------------------ MUZYKA

@Composable
private fun AudioPlayer(player: Player, state: PlayerUiState, onClose: () -> Unit) {
    val art: Any? = state.artwork ?: state.artworkUri
    val scale by animateFloatAsState(if (state.isPlaying) 1f else 0.9f, tween(450), label = "art")

    Box(Modifier.fillMaxSize()) {
        // Rozmyte tło z okładki
        if (art != null) {
            ArtImage(
                art,
                Modifier
                    .fillMaxSize()
                    .scale(1.4f)
                    .blur(70.dp)
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.55f),
                            Brand.Bg.copy(alpha = 0.85f),
                            Brand.Bg,
                        )
                    )
                )
        )

        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(safeAll)
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.KeyboardArrowDown, L.s(R.string.cd_back), tint = Color.White, modifier = Modifier.size(32.dp))
                }
                Text(
                    L.s(R.string.now_playing).uppercase(Locale.getDefault()),
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                SleepButton { }
                SpeedButton(player, state.speed) { }
            }

            Spacer(Modifier.weight(0.6f))

            Box(
                Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .scale(scale)
                    .shadow(32.dp, RoundedCornerShape(28.dp), ambientColor = Brand.Red, spotColor = Brand.Violet)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brand.gradient),
                contentAlignment = Alignment.Center,
            ) {
                if (art != null) {
                    ArtImage(art, Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(96.dp))
                }
            }

            Spacer(Modifier.weight(0.5f))

            Text(
                state.title, color = Color.White, style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            Text(
                state.artist ?: "SlayTube", color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(18.dp))
            SeekBar(player, state) { }
            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundIcon(Icons.Rounded.SkipPrevious, L.s(R.string.cd_previous), 52.dp, enabled = true) {
                    if (state.hasPrevious && player.currentPosition < 3000) player.seekToPreviousMediaItem()
                    else player.seekTo(0)
                }
                RoundIcon(Icons.Rounded.Replay10, L.s(R.string.pip_rewind), 52.dp) { player.seekBack() }
                PlayButton(state, 84.dp) { togglePlay(player, state) }
                RoundIcon(Icons.Rounded.Forward10, L.s(R.string.pip_forward), 52.dp) { player.seekForward() }
                RoundIcon(Icons.Rounded.SkipNext, L.s(R.string.cd_next), 52.dp, enabled = state.hasNext) {
                    player.seekToNextMediaItem()
                }
            }
            Spacer(Modifier.height(14.dp))
            var showQueue by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { player.shuffleModeEnabled = !player.shuffleModeEnabled }) {
                    Icon(
                        Icons.Rounded.Shuffle, L.s(R.string.shuffle),
                        tint = if (state.shuffle) Brand.Pink else Color.White.copy(alpha = 0.7f)
                    )
                }
                IconButton(onClick = {
                    player.repeatMode = when (player.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }) {
                    Icon(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        L.s(R.string.repeat),
                        tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) Brand.Pink else Color.White.copy(alpha = 0.7f)
                    )
                }
                IconButton(onClick = { showQueue = true }) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, L.s(R.string.queue), tint = Color.White.copy(alpha = 0.85f))
                }
            }
            if (showQueue) QueueSheet(player, state) { showQueue = false }
            Spacer(Modifier.weight(0.4f))

            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ArtImage(art: Any, modifier: Modifier) {
    if (art is ImageBitmap) {
        Image(art, null, modifier = modifier, contentScale = ContentScale.Crop)
    } else {
        AsyncImage(model = art, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
    }
}

// ------------------------------------------------------------------ WSPÓLNE

private fun togglePlay(player: Player, state: PlayerUiState) {
    when {
        state.ended -> {
            player.seekTo(0); player.play()
        }
        player.isPlaying -> player.pause()
        else -> {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }
}

@Composable
private fun PlayButton(state: PlayerUiState, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .shadow(18.dp, CircleShape, ambientColor = Brand.Red, spotColor = Brand.Red)
            .clip(CircleShape)
            .background(Brand.gradient)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val icon = when {
            state.ended -> Icons.Rounded.Replay
            state.isPlaying -> Icons.Rounded.Pause
            else -> Icons.Rounded.PlayArrow
        }
        Icon(
            icon, L.s(if (state.isPlaying) R.string.pip_pause else R.string.pip_play),
            tint = Color.White, modifier = Modifier.size(size * 0.5f)
        )
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, desc: String, size: Dp, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, desc, tint = Color.White.copy(alpha = if (enabled) 1f else 0.35f),
            modifier = Modifier.size(size * 0.55f)
        )
    }
}

@Composable
private fun SeekBar(player: Player, state: PlayerUiState, onInteract: () -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val duration = state.duration
    val progress = if (duration > 0) state.position.toFloat() / duration else 0f
    val shown = if (dragging) dragValue else progress

    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            // Bufor
            if (duration > 0) {
                Box(
                    Modifier
                        .padding(horizontal = 10.dp)
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((state.buffered.toFloat() / duration).coerceIn(0f, 1f))
                            .background(Color.White.copy(alpha = 0.22f))
                    )
                }
            }
            Slider(
                value = shown.coerceIn(0f, 1f),
                onValueChange = {
                    dragging = true
                    dragValue = it
                    onInteract()
                },
                onValueChangeFinished = {
                    if (duration > 0) player.seekTo((dragValue * duration).toLong())
                    dragging = false
                    onInteract()
                },
                enabled = duration > 0,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Brand.Pink,
                    inactiveTrackColor = Color.Transparent,
                    disabledInactiveTrackColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            Text(
                time(if (dragging) (dragValue * duration).toLong() else state.position),
                color = Color.White, style = MaterialTheme.typography.labelMedium
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (duration > 0) time(duration) else "--:--",
                color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun SpeedButton(player: Player, speed: Float, onInteract: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Text(
            speedLabel(speed),
            color = if (speed != 1f) Brand.Pink else Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { open = true; onInteract() }
                .padding(horizontal = 10.dp, vertical = 8.dp)
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                L.s(R.string.player_speed),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { s ->
                DropdownMenuItem(
                    text = {
                        Text(
                            if (s == 1f) "1x • " + L.s(R.string.speed_normal) else speedLabel(s),
                            color = if (s == speed) Brand.Pink else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (s == speed) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    onClick = {
                        player.setPlaybackSpeed(s)
                        open = false
                        onInteract()
                    }
                )
            }
        }
    }
}

private fun speedLabel(s: Float): String {
    val t = if (s % 1f == 0f) s.toInt().toString() else s.toString().trimEnd('0')
    return "${t}x"
}

private fun time(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}


@Composable
private fun SleepButton(onInteract: () -> Unit) {
    val timer by SleepTimer.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer) {
        while (timer.endAt != null) {
            now = System.currentTimeMillis()
            delay(1000.milliseconds)
        }
    }
    Box {
        Row(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { open = true; onInteract() }
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Bedtime, L.s(R.string.sleep_timer),
                tint = if (timer.active) Brand.Pink else Color.White,
                modifier = Modifier.size(22.dp)
            )
            val end = timer.endAt
            if (end != null) {
                Text(
                    " " + time((end - now).coerceAtLeast(0)),
                    color = Brand.Pink, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                L.s(R.string.sleep_timer),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            listOf(5, 15, 30, 45, 60, 90).forEach { m ->
                DropdownMenuItem(
                    text = { Text(L.s(R.string.sleep_minutes, m)) },
                    onClick = { SleepTimer.start(m); open = false; onInteract() }
                )
            }
            DropdownMenuItem(
                text = { Text(L.s(R.string.sleep_end_of_track)) },
                onClick = { SleepTimer.endOfTrack(); open = false; onInteract() }
            )
            if (timer.active) {
                DropdownMenuItem(
                    text = { Text(L.s(R.string.sleep_off), color = MaterialTheme.colorScheme.error) },
                    onClick = { SleepTimer.cancel(); open = false; onInteract() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSheet(player: Player, state: PlayerUiState, onDismiss: () -> Unit) {
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var version by remember { mutableIntStateOf(0) }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Text(
            L.s(R.string.queue) + " (" + state.itemCount + ")",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
        val count = remember(version, state.itemCount) { state.itemCount }
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
        ) {
            items(count) { i ->
                if (i >= player.mediaItemCount) return@items
                val item = player.getMediaItemAt(i)
                val current = i == state.currentIndex
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { player.seekTo(i, 0); player.play() }
                        .background(if (current) Brand.Pink.copy(alpha = 0.12f) else Color.Transparent)
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${i + 1}", style = MaterialTheme.typography.labelMedium,
                        color = if (current) Brand.Pink else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(32.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.mediaMetadata.title?.toString().orEmpty(),
                            style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (current) Brand.Pink else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                        )
                        Text(
                            item.mediaMetadata.artist?.toString().orEmpty(),
                            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!current) {
                        IconButton(onClick = { player.removeMediaItem(i); version++ }) {
                            Icon(Icons.Rounded.Close, L.s(R.string.remove_from_queue), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
