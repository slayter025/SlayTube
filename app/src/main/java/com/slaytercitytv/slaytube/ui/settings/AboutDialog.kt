package com.slaytercitytv.slaytube.ui.settings

import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material3.OutlinedButton
import com.slaytercitytv.slaytube.util.AppConfig
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.engine.Engine
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.ui.theme.gradient
import com.slaytercitytv.slaytube.util.L

private const val CHANNEL_URL = "https://www.youtube.com/@SlayterCityTV"
private const val DONATE_URL = "https://buycoffee.to/slayter"
private const val AVATAR_URL =
    "https://yt3.googleusercontent.com/NZ1SdlgYXGlwMVMjmvZFrkQwZgP7tqaIBQIibpw_NXtVj3y-SyN-gR9ZyYQ-HvjhITPEAAJ0PZw=s256-c-k-c0x00ffffff-no-rj"

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun appVersion(context: Context): String = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else 0L
    "${info.versionName} ($code)"
}.getOrDefault("?")

@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val engine by Engine.state.collectAsStateWithLifecycle()
    var media by remember { mutableStateOf<String?>(null) }
    var mediaChecked by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        media = runCatching { Engine.mediaModuleVersion() }.getOrNull()
        mediaChecked = true
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 32.dp)
                .fillMaxWidth()
                .heightIn(max = 720.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(32.dp)),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                // Nagłówek z gradientem
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(Brand.Red.copy(alpha = 0.45f), Brand.Violet.copy(alpha = 0.35f), Color.Transparent)
                            )
                        )
                        .padding(top = 28.dp, bottom = 20.dp),
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 8.dp)
                    ) { Icon(Icons.Rounded.Close, L.s(R.string.close)) }

                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        com.slaytercitytv.slaytube.ui.components.AppLogo(size = 76.dp)
                        Spacer(Modifier.height(12.dp))
                        Text("SlayTube", style = MaterialTheme.typography.headlineLarge.gradient())
                        Text(
                            L.s(R.string.about_private),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    // Wersje
                    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(Modifier.padding(vertical = 6.dp)) {
                            VersionRow(Icons.Rounded.PhoneAndroid, L.s(R.string.about_app_version), appVersion(context))
                            VersionRow(
                                Icons.Rounded.Memory, L.s(R.string.about_engine_version),
                                when (val s = engine) {
                                    is Engine.State.Ready -> s.version ?: L.s(R.string.about_unknown)
                                    Engine.State.Updating, Engine.State.Initializing -> L.s(R.string.about_checking)
                                    is Engine.State.Error -> L.s(R.string.about_unknown)
                                }
                            )
                            VersionRow(
                                Icons.Rounded.MovieFilter, L.s(R.string.about_media_version),
                                media ?: L.s(if (mediaChecked) R.string.about_unknown else R.string.about_checking)
                            )
                        }
                    }

                    Section(L.s(R.string.about_why_title), L.s(R.string.about_why))
                    Section(L.s(R.string.about_store_title), L.s(R.string.about_store))
                    Section(L.s(R.string.about_size_title), L.s(R.string.about_size))
                    Section(L.s(R.string.about_privacy_title), L.s(R.string.about_privacy))
                    Section(L.s(R.string.about_legal_title), L.s(R.string.about_legal))

                    SectionTitle(L.s(R.string.about_features_title))
                    listOf(
                        R.string.about_f1, R.string.about_f2, R.string.about_f3, R.string.about_f4,
                        R.string.about_f5, R.string.about_f6, R.string.about_f7, R.string.about_f8,
                    ).forEach { Feature(L.s(it)) }

                    // Autor
                    SectionTitle(L.s(R.string.about_author))
                    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Avatar z kanału YouTube; zanim się wczyta (lub bez internetu) widać literę S
                                Box(
                                    Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(Brand.gradient)
                                        .border(2.dp, Brand.Pink, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("S", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                                    AsyncImage(
                                        model = AVATAR_URL,
                                        contentDescription = "Slayter",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape),
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text("Slayter", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Slayter Labs",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFFFF0033))
                                    .clickable { openUrl(context, CHANNEL_URL) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    L.s(R.string.about_channel), color = Color.White,
                                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    // Wsparcie
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFFFFB547), Color(0xFFFF7A45))))
                            .clickable { openUrl(context, DONATE_URL) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.LocalCafe, null, tint = Color.White)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                L.s(R.string.about_donate), color = Color.White,
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                            )
                            Text(
                                L.s(R.string.about_donate_sub), color = Color.White.copy(alpha = 0.9f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    // Kod źródłowy i licencje
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { openUrl(context, AppConfig.GITHUB_URL) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Icon(Icons.Rounded.Code, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(L.s(R.string.about_source), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showLicenses = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            Icon(Icons.Rounded.Gavel, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(L.s(R.string.licenses_short), maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
    if (showLicenses) LicensesDialog(onDismiss = { showLicenses = false })
}

@Composable
private fun VersionRow(icon: ImageVector, label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Brand.Pink, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = Brand.Pink,
        modifier = Modifier.padding(top = 20.dp, bottom = 8.dp, start = 4.dp),
    )
}

@Composable
private fun Section(title: String, body: String) {
    SectionTitle(title)
    Text(
        body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun Feature(text: String) {
    Row(Modifier.padding(vertical = 4.dp, horizontal = 4.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 1.dp)
                .size(18.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Check, null, tint = Brand.Pink, modifier = Modifier.size(12.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
