package com.slaytercitytv.slaytube.ui.settings

import android.content.Intent
import androidx.core.net.toUri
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.ui.components.SheetHandle
import com.slaytercitytv.slaytube.ui.components.SlayBottomSheet
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.util.AppConfig
import com.slaytercitytv.slaytube.util.L

private data class OssLib(val name: String, val author: String, val license: String, val url: String, val usage: Int? = null)

/** Komponenty open source. Jedyne miejsce, gdzie silnik i ffmpeg są z nazwy, bo tego chcą ich licencje. */
private val LIBS = listOf(
    OssLib("SlayTube", "Slayter Labs", "GPL-3.0", AppConfig.GITHUB_URL, R.string.oss_use_app),
    OssLib("yt-dlp", "yt-dlp contributors", "Unlicense", "https://github.com/yt-dlp/yt-dlp", R.string.oss_use_engine),
    OssLib("youtubedl-android", "yausername, JunkFood02", "GPL-3.0", "https://github.com/yausername/youtubedl-android", R.string.oss_use_bridge),
    OssLib("FFmpeg", "FFmpeg developers", "LGPL-2.1+ / GPL", "https://ffmpeg.org/legal.html", R.string.oss_use_media),
    OssLib("Python", "Python Software Foundation", "PSF License", "https://docs.python.org/3/license.html", R.string.oss_use_python),
    OssLib("QuickJS", "Fabrice Bellard, Charlie Gordon", "MIT", "https://bellard.org/quickjs/", R.string.oss_use_js),
    OssLib("Jackson", "FasterXML", "Apache-2.0", "https://github.com/FasterXML/jackson"),
    OssLib("Apache Commons Compress", "Apache Software Foundation", "Apache-2.0", "https://commons.apache.org/proper/commons-compress/"),
    OssLib("AndroidX, Jetpack Compose, Material 3", "Google / AOSP", "Apache-2.0", "https://developer.android.com/jetpack/androidx"),
    OssLib("Media3 (ExoPlayer)", "Google / AOSP", "Apache-2.0", "https://github.com/androidx/media"),
    OssLib("WorkManager, Glance", "Google / AOSP", "Apache-2.0", "https://developer.android.com/jetpack/androidx"),
    OssLib("Kotlin, kotlinx.coroutines", "JetBrains", "Apache-2.0", "https://github.com/JetBrains/kotlin"),
    OssLib("Coil", "Coil contributors", "Apache-2.0", "https://github.com/coil-kt/coil"),
)

@Composable
fun LicensesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    SlayBottomSheet(onDismiss = onDismiss) { close ->
        run {
            Column {
                SheetHandle(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(L.s(R.string.licenses_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            L.s(R.string.licenses_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = close) { Icon(Icons.Rounded.Close, L.s(R.string.close)) }
                }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(LIBS) { lib ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, lib.url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(lib.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(lib.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                lib.usage?.let {
                                    Text(L.s(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Brand.Violet.copy(alpha = 0.18f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(lib.license, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    item {
                        Text(
                            L.s(R.string.licenses_footer),
                            Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
