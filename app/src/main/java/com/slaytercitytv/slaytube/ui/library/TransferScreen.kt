package com.slaytercitytv.slaytube.ui.library

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.CircularProgressIndicator
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.rounded.Lan
import com.slaytercitytv.slaytube.util.findActivity
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.slaytercitytv.slaytube.transfer.MdnsResponder
import com.slaytercitytv.slaytube.ui.components.SlaySheet
import com.slaytercitytv.slaytube.ui.components.SheetField
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.transfer.TransferServer
import com.slaytercitytv.slaytube.ui.components.SheetHeaderBrush
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.util.L

private const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

private val MEDIA_PERMISSIONS = if (Build.VERSION.SDK_INT >= 33) {
    listOf(android.Manifest.permission.READ_MEDIA_VIDEO, android.Manifest.permission.READ_MEDIA_AUDIO, android.Manifest.permission.READ_MEDIA_IMAGES)
} else {
    listOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
}

/** Ekran przesyłania przez Wi-Fi: adres i kod do wpisania na komputerze, postęp przesyłania */
@Composable
fun TransferScreen(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val st by TransferServer.state.collectAsStateWithLifecycle()

    // Android 17+ blokuje połączenia w sieci lokalnej bez zgody użytkownika
    fun hasLocalNetwork() = Build.VERSION.SDK_INT < 37 ||
        ContextCompat.checkSelfPermission(context, LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(hasLocalNetwork()) }
    var askedOnce by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = ok
        askedOnce = true
    }
    // pliki sprzed ponownej instalacji wymagają zgody na odczyt
    fun hasMedia() = MEDIA_PERMISSIONS.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    var mediaAllowed by remember { mutableStateOf(hasMedia()) }
    val mediaPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        mediaAllowed = hasMedia()
    }
    LaunchedEffect(Unit) { if (!allowed) permission.launch(LOCAL_NETWORK) }
    var showAddress by remember { mutableStateOf(false) }
    if (showAddress) AddressSheet(onDismiss = { showAddress = false }, onSaved = {
        TransferServer.stop()
        if (allowed) TransferServer.start(context)
    })

    // serwer działa tylko przy otwartym ekranie, a ekran nie gaśnie w trakcie
    DisposableEffect(allowed) {
        if (allowed) {
            TransferServer.start(context)
            view.keepScreenOn = true
        }
        onDispose {
            view.keepScreenOn = false
            TransferServer.stop()
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, L.s(R.string.close)) }
                    Text(L.s(R.string.tr_title), style = MaterialTheme.typography.headlineSmall)
                }
                Text(
                    L.s(R.string.tr_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(16.dp))

                if (!allowed) {
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Lan, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(10.dp))
                            Text(L.s(R.string.tr_perm_title), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                L.s(R.string.tr_perm_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            // po odmowie system czasem już nie pokazuje okna, wtedy zostają ustawienia aplikacji
                            val blocked = askedOnce && context.findActivity()?.let {
                                !ActivityCompat.shouldShowRequestPermissionRationale(it, LOCAL_NETWORK)
                            } == true
                            Button(onClick = {
                                if (blocked) {
                                    context.startActivity(
                                        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } else permission.launch(LOCAL_NETWORK)
                            }) { Text(L.s(if (blocked) R.string.tr_perm_settings else R.string.tr_perm_allow)) }
                        }
                    }
                } else if (st.portBusy != null) {
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(10.dp))
                            Text(L.s(R.string.tr_port_busy, st.portBusy!!), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(L.s(R.string.tr_port_busy_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { showAddress = true }) { Text(L.s(R.string.tr_change_address)) }
                        }
                    }
                } else if (st.noWifi) {
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.WifiOff, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(10.dp))
                            Text(L.s(R.string.tr_no_wifi), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                L.s(R.string.tr_no_wifi_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { TransferServer.stop(); TransferServer.start(context) }) { Text(L.s(R.string.tr_retry)) }
                        }
                    }
                } else {
                    // dopóki serwer startuje, szkielet karty zamiast niepełnego adresu
                    AnimatedContent(
                        targetState = st.running && st.address != null,
                        transitionSpec = {
                            (fadeIn(tween(400)) + scaleIn(tween(400), initialScale = 0.97f)) togetherWith fadeOut(tween(200))
                        },
                        label = "transferCard",
                    ) { ready ->
                        if (!ready) LoadingCard() else {
                        // adres i kod w karcie w kolorach marki
                        val muted = Color(0xFFC9C9D6)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(SheetHeaderBrush)
                                .border(1.dp, Color(0xFF5A2A55), RoundedCornerShape(20.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (st.hotspot) {
                                Text(L.s(R.string.tr_hotspot), style = MaterialTheme.typography.bodySmall, color = Brand.Pink, textAlign = TextAlign.Center)
                                Spacer(Modifier.height(8.dp))
                            }
                            if (st.openNetwork) {
                                Text(
                                    L.s(R.string.tr_open_network),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFFC46B),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0x33FFB020))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                                Spacer(Modifier.height(10.dp))
                            }
                            Text(L.s(R.string.tr_open_browser), style = MaterialTheme.typography.bodyMedium, color = muted)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "http://" + (st.host ?: st.address ?: "..."),
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            // adres IP jako zapas, gdy urządzenie nie rozpoznaje nazw .local
                            if (st.host != null && st.address != null) {
                                Spacer(Modifier.height(4.dp))
                                Text(L.s(R.string.tr_ip_fallback, "http://" + st.address), style = MaterialTheme.typography.bodySmall, color = muted, textAlign = TextAlign.Center)
                            }
                            if (st.nameConflict) {
                                Spacer(Modifier.height(6.dp))
                                Text(L.s(R.string.tr_name_conflict, Settings.current.transferName), style = MaterialTheme.typography.bodySmall, color = Color(0xFFFF8FA8), textAlign = TextAlign.Center)
                            }
                            Spacer(Modifier.height(16.dp))
                            Text(L.s(R.string.tr_code), style = MaterialTheme.typography.bodySmall, color = muted)
                            Text(
                                st.pin.toCharArray().joinToString(" "),
                                fontSize = 30.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = Brand.Pink,
                            )
                            st.address?.let { addr ->
                                Spacer(Modifier.height(16.dp))
                                // QR z IP (nie każdy zna .local) i kodem do logowania
                                QrCode("http://$addr/#pin=${st.pin}", Modifier.size(168.dp))
                                Spacer(Modifier.height(8.dp))
                                Text(L.s(R.string.tr_qr), style = MaterialTheme.typography.bodySmall, color = muted, textAlign = TextAlign.Center)
                            }
                            Spacer(Modifier.height(10.dp))
                            TextButton(onClick = { showAddress = true }) {
                                Text(L.s(R.string.tr_change_address), color = Brand.Pink)
                            }
                        }
                        }
                    }

                    // stan połączeń dopiero po starcie, razem z kartą adresu
                    AnimatedVisibility(visible = st.running, enter = fadeIn(tween(400)) + expandVertically(tween(400))) {
                        Column {
                            Spacer(Modifier.height(12.dp))
                            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Computer, null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            if (st.clients.isEmpty()) L.s(R.string.tr_waiting) else L.s(R.string.tr_connected, st.clients.size),
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                    }
                                    st.current?.let { name ->
                                        Spacer(Modifier.height(12.dp))
                                        Text(name, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                        Spacer(Modifier.height(6.dp))
                                        if (st.progress >= 0f) {
                                            LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth())
                                        } else {
                                            LinearProgressIndicator(Modifier.fillMaxWidth())
                                        }
                                    }
                                    st.lastError?.let {
                                        Spacer(Modifier.height(10.dp))
                                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    }
                                    if (st.sent + st.received > 0) {
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            L.s(R.string.tr_counts, st.sent, st.received),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (allowed && !st.noWifi && !mediaAllowed) {
                    Spacer(Modifier.height(12.dp))
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.FolderOpen, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Text(L.s(R.string.tr_media_title), style = MaterialTheme.typography.bodyLarge)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(L.s(R.string.tr_media_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { mediaPermission.launch(MEDIA_PERMISSIONS.toTypedArray()) }) { Text(L.s(R.string.tr_perm_allow)) }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    L.s(R.string.tr_how).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoRow(Icons.Rounded.Wifi, L.s(R.string.tr_info_wifi))
                    InfoRow(Icons.Rounded.SwapVert, L.s(R.string.tr_info_both))
                    InfoRow(Icons.Rounded.Lock, L.s(R.string.tr_info_private))
                }

                Spacer(Modifier.height(20.dp))
                OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(L.s(R.string.tr_stop))
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, text: String) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** kod QR rysowany z macierzy ZXing, biały kwadrat z marginesem */
@Composable
private fun QrCode(text: String, modifier: Modifier = Modifier) {
    val matrix = remember(text) {
        runCatching { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0)) }.getOrNull()
    } ?: return
    Canvas(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .padding(10.dp)
    ) {
        val cell = size.minDimension / matrix.width
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            if (matrix[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}

/** nazwa w sieci i port, zapis restartuje przesyłanie */
@Composable
private fun AddressSheet(onDismiss: () -> Unit, onSaved: () -> Unit) {
    val cur = Settings.current
    var name by remember { mutableStateOf(cur.transferName) }
    var port by remember { mutableStateOf(cur.transferPort.toString()) }
    val nameOk = MdnsResponder.isValidName(name)
    val portNum = port.toIntOrNull()
    val portOk = portNum != null && portNum in 1024..65535

    SlaySheet(title = L.s(R.string.tr_change_address), icon = Icons.Rounded.Dns, onDismiss = onDismiss) { close ->
        Text(L.s(R.string.tr_address_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        SheetField(
            value = name,
            onValueChange = { v -> name = v.lowercase().filter { it.isLetterOrDigit() && it.code < 128 || it == '-' }.take(30) },
            label = L.s(R.string.tr_name_label),
            keyboardType = KeyboardType.Ascii,
            isError = name.isNotEmpty() && !nameOk,
            supportingText = if (name.isNotEmpty() && !nameOk) L.s(R.string.tr_name_invalid) else L.s(R.string.tr_name_preview, "http://$name.local:${portNum ?: cur.transferPort}"),
        )
        Spacer(Modifier.height(8.dp))
        SheetField(
            value = port,
            onValueChange = { v -> port = v.filter { it.isDigit() }.take(5) },
            label = L.s(R.string.tr_port_label),
            keyboardType = KeyboardType.Number,
            isError = port.isNotEmpty() && !portOk,
            supportingText = if (port.isNotEmpty() && !portOk) L.s(R.string.tr_port_invalid) else L.s(R.string.tr_port_hint),
        )
        Spacer(Modifier.height(16.dp))
        Button(
            enabled = nameOk && portOk,
            onClick = {
                Settings.update { it.copy(transferName = name, transferPort = portNum!!) }
                onSaved()
                close()
            },
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) { Text(L.s(R.string.save)) }
        TextButton(onClick = close, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(L.s(R.string.cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** szkielet karty z adresem: pulsujące paski w miejscu adresu, kodu i QR */
@Composable
private fun LoadingCard() {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.18f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "alpha",
    )
    val bar = Color.White.copy(alpha = pulse)
    @Composable
    fun Bar(width: Float, height: androidx.compose.ui.unit.Dp) = Box(
        Modifier
            .fillMaxWidth(width)
            .height(height)
            .clip(RoundedCornerShape(8.dp))
            .background(bar)
    )
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(SheetHeaderBrush)
            .border(1.dp, Color(0xFF5A2A55), RoundedCornerShape(20.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Bar(0.55f, 14.dp)
        Spacer(Modifier.height(12.dp))
        Bar(0.8f, 28.dp)
        Spacer(Modifier.height(8.dp))
        Bar(0.6f, 12.dp)
        Spacer(Modifier.height(18.dp))
        Bar(0.25f, 12.dp)
        Spacer(Modifier.height(8.dp))
        Bar(0.45f, 36.dp)
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .size(168.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(bar),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(Modifier.size(36.dp), color = Color.White, strokeWidth = 3.dp)
        }
        Spacer(Modifier.height(12.dp))
        Text(L.s(R.string.tr_starting), style = MaterialTheme.typography.bodyMedium, color = Color(0xFFC9C9D6), textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
    }
}
