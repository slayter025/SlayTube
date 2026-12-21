package com.slaytercitytv.slaytube.ui.viewer

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.ui.theme.SlayTheme
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.LocaleHelper
import kotlinx.coroutines.launch

/** Podgląd pobranych okładek w aplikacji: przybliżanie palcami, podwójne dotknięcie, udostępnianie */
class ImageViewerActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val uris = intent.getStringArrayListExtra(EXTRA_URIS).orEmpty().map { Uri.parse(it) }
        val mimes = intent.getStringArrayListExtra(EXTRA_MIMES).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (uris.isEmpty()) { finish(); return }
        setContent {
            SlayTheme(forceDark = true) {
                Viewer(uris, title, onBack = ::finish, onAction = { action, index ->
                    val uri = uris[index]
                    val mime = mimes.getOrNull(index) ?: "image/*"
                    val i = when (action) {
                        Action.SHARE -> Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                            L.s(R.string.share),
                        )
                        Action.OPEN -> Intent.createChooser(
                            Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                            L.s(R.string.open_with),
                        )
                        // systemowe "Ustaw jako": tapeta, zdjęcie kontaktu itp.
                        Action.SET_AS -> Intent.createChooser(
                            Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(uri, mime).putExtra("mimeType", mime)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                            L.s(R.string.viewer_set_as),
                        )
                    }
                    runCatching { startActivity(i) }
                })
            }
        }
    }

    enum class Action { SHARE, OPEN, SET_AS }

    companion object {
        private const val EXTRA_URIS = "uris"
        private const val EXTRA_MIMES = "mimes"
        private const val EXTRA_TITLE = "title"

        fun intent(context: Context, uris: List<String>, mimes: List<String>, title: String): Intent =
            Intent(context, ImageViewerActivity::class.java)
                .putStringArrayListExtra(EXTRA_URIS, ArrayList(uris))
                .putStringArrayListExtra(EXTRA_MIMES, ArrayList(mimes))
                .putExtra(EXTRA_TITLE, title)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

@Composable
private fun Viewer(uris: List<Uri>, title: String, onBack: () -> Unit, onAction: (ImageViewerActivity.Action, Int) -> Unit) {
    val pager = rememberPagerState { uris.size }
    var controls by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // przy przybliżonym obrazku przesuwanie palcem rusza obrazek, a nie przełącza stron
        HorizontalPager(state = pager, userScrollEnabled = !zoomed, modifier = Modifier.fillMaxSize()) { page ->
            ZoomableImage(
                uri = uris[page],
                onTap = { controls = !controls },
                onZoomChange = { if (page == pager.currentPage) zoomed = it },
            )
        }

        // górny pasek
        AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, L.s(R.string.close), tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (uris.size > 1) {
                        Text("${pager.currentPage + 1} / ${uris.size}", color = Color(0xFFC9C9D6), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // dolny pasek z akcjami
        AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                    .navigationBarsPadding()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ViewerAction(Icons.Rounded.Share, L.s(R.string.share)) { onAction(ImageViewerActivity.Action.SHARE, pager.currentPage) }
                ViewerAction(Icons.Rounded.Wallpaper, L.s(R.string.viewer_set_as)) { onAction(ImageViewerActivity.Action.SET_AS, pager.currentPage) }
                ViewerAction(Icons.AutoMirrored.Rounded.OpenInNew, L.s(R.string.viewer_open_other)) { onAction(ImageViewerActivity.Action.OPEN, pager.currentPage) }
            }
        }
    }
}

@Composable
private fun ViewerAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick) { Icon(icon, label, tint = Color.White) }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

/** obrazek z przybliżaniem: dwa palce albo podwójne dotknięcie, przesuwanie po przybliżeniu */
@Composable
private fun ZoomableImage(uri: Uri, onTap: () -> Unit, onZoomChange: (Boolean) -> Unit) {
    val scale = remember { Animatable(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()

    fun clamp(o: Offset, s: Float, w: Float, h: Float): Offset {
        val maxX = (w * (s - 1f)) / 2f
        val maxY = (h * (s - 1f)) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(uri) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tap ->
                        scope.launch {
                            if (scale.value > 1.05f) {
                                offset = Offset.Zero
                                scale.animateTo(1f)
                                onZoomChange(false)
                            } else {
                                // przybliżenie w miejscu dotknięcia
                                val target = 2.5f
                                val center = Offset(size.width / 2f, size.height / 2f)
                                offset = clamp((center - tap) * (target - 1f), target, size.width.toFloat(), size.height.toFloat())
                                scale.animateTo(target)
                                onZoomChange(true)
                            }
                        }
                    },
                )
            }
            .pointerInput(uri) {
                // ruch łapię tylko przy dwóch palcach albo przybliżonym obrazku,
                // inaczej przesunięcie jednym palcem zostaje dla przełączania stron
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers >= 2 || scale.value > 1.01f) {
                            val s = (scale.value * event.calculateZoom()).coerceIn(1f, 5f)
                            scope.launch { scale.snapTo(s) }
                            offset = if (s <= 1f) Offset.Zero
                            else clamp(offset + event.calculatePan(), s, size.width.toFloat(), size.height.toFloat())
                            onZoomChange(s > 1.05f)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = uri,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}
