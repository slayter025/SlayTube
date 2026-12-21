package com.slaytercitytv.slaytube.ui.library

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.transfer.TransferClient
import com.slaytercitytv.slaytube.transfer.TransferClient.Phase
import com.slaytercitytv.slaytube.ui.components.SheetField
import com.slaytercitytv.slaytube.ui.components.SheetHeaderBrush
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.util.Fmt
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.findActivity

private const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

/** Odbieranie plików z drugiego telefonu: skan kodu QR, wybór plików, pobranie do biblioteki */
@Composable
fun ReceiveScreen(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val st by TransferClient.state.collectAsStateWithLifecycle()

    fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    var netAllowed by remember { mutableStateOf(Build.VERSION.SDK_INT < 37 || granted(LOCAL_NETWORK)) }
    val netPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { netAllowed = it }
    var camAllowed by remember { mutableStateOf(granted(Manifest.permission.CAMERA)) }
    var camAsked by remember { mutableStateOf(false) }
    val camPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camAllowed = it; camAsked = true }
    LaunchedEffect(Unit) { if (!netAllowed) netPermission.launch(LOCAL_NETWORK) }

    // połączenie żyje tylko przy otwartym ekranie
    DisposableEffect(Unit) { onDispose { TransferClient.reset() } }
    DisposableEffect(st.phase) {
        view.keepScreenOn = st.phase == Phase.RECEIVING
        onDispose { view.keepScreenOn = false }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, L.s(R.string.close)) }
                    Text(L.s(R.string.rc_title), style = MaterialTheme.typography.headlineSmall)
                }
                when (st.phase) {
                    Phase.IDLE, Phase.CONNECTING -> ConnectStep(
                        st = st,
                        netAllowed = netAllowed,
                        onAskNet = { netPermission.launch(LOCAL_NETWORK) },
                        camAllowed = camAllowed,
                        onAskCam = {
                            val blocked = camAsked && context.findActivity()?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false
                            if (blocked) {
                                context.startActivity(
                                    Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } else camPermission.launch(Manifest.permission.CAMERA)
                        },
                    )
                    Phase.LIST -> ListStep(st, onReceive = { TransferClient.receive(context, it) })
                    Phase.RECEIVING, Phase.DONE -> ProgressStep(st, onClose = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.ConnectStep(
    st: TransferClient.State,
    netAllowed: Boolean,
    onAskNet: () -> Unit,
    camAllowed: Boolean,
    onAskCam: () -> Unit,
) {
    var address by remember { mutableStateOf(st.address) }
    var pin by remember { mutableStateOf("") }
    var scanError by remember { mutableStateOf<String?>(null) }
    val connecting = st.phase == Phase.CONNECTING

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Text(
            L.s(R.string.rc_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(16.dp))

        if (!netAllowed) {
            InfoCard(Icons.Rounded.Lan, L.s(R.string.tr_perm_title), L.s(R.string.rc_perm_sub), L.s(R.string.tr_perm_allow), onAskNet)
            Spacer(Modifier.height(12.dp))
        }

        if (camAllowed) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (!connecting) {
                    QrScanner(Modifier.fillMaxSize()) { text ->
                        val parsed = TransferClient.parse(text)
                        if (parsed?.second == null) {
                            scanError = L.s(R.string.rc_not_ours)
                            false
                        } else {
                            scanError = null
                            address = parsed.first
                            TransferClient.connect(parsed.first, parsed.second!!)
                            true
                        }
                    }
                } else {
                    CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
                }
                Text(
                    scanError ?: L.s(if (connecting) R.string.rc_connecting else R.string.rc_scan),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        } else {
            InfoCard(Icons.Rounded.CameraAlt, L.s(R.string.rc_camera_title), L.s(R.string.rc_camera_sub), L.s(R.string.rc_camera_allow), onAskCam)
        }

        st.error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 4.dp))
        }

        Spacer(Modifier.height(20.dp))
        Text(
            L.s(R.string.rc_manual).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        SheetField(
            value = address,
            onValueChange = { v -> address = v.trim().removePrefix("http://") },
            label = L.s(R.string.rc_address),
            keyboardType = KeyboardType.Uri,
            placeholder = L.s(R.string.rc_address_hint),
        )
        Spacer(Modifier.height(8.dp))
        SheetField(
            value = pin,
            onValueChange = { v -> pin = v.filter { it.isDigit() }.take(4) },
            label = L.s(R.string.rc_pin),
            keyboardType = KeyboardType.NumberPassword,
        )
        Spacer(Modifier.height(12.dp))
        Button(
            enabled = !connecting && address.isNotBlank() && pin.length == 4,
            onClick = { TransferClient.connect(address, pin) },
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) { Text(L.s(R.string.rc_connect)) }
        Spacer(Modifier.height(16.dp))
    }
}

private const val F_ALL = 0
private const val F_VIDEO = 1
private const val F_AUDIO = 2
private const val F_IMAGE = 3

@Composable
private fun ColumnScope.ListStep(st: TransferClient.State, onReceive: (Set<String>) -> Unit) {
    var filter by remember { mutableStateOf(F_ALL) }
    var selected by remember(st.items) { mutableStateOf(emptySet<String>()) }
    val shown = st.items.filter {
        when (filter) {
            F_VIDEO -> it.kind == "video"
            F_AUDIO -> it.kind == "audio"
            F_IMAGE -> it.kind == "image"
            else -> true
        }
    }

    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.PhoneAndroid, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Text(L.s(R.string.rc_connected, st.address), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton(onClick = { TransferClient.reset() }) { Text(L.s(R.string.rc_disconnect)) }
        }
    }
    Spacer(Modifier.height(10.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val chips = listOf(F_ALL to R.string.wt_all, F_VIDEO to R.string.lib_videos, F_AUDIO to R.string.wt_music, F_IMAGE to R.string.wt_covers)
        items(chips) { (f, label) ->
            FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(L.s(label)) })
        }
    }
    val allShown = shown.isNotEmpty() && shown.all { it.id in selected }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            L.s(R.string.rc_count, selected.size, st.items.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        TextButton(enabled = shown.isNotEmpty(), onClick = {
            val ids = shown.map { it.id }.toSet()
            selected = if (allShown) selected - ids else selected + ids
        }) { Text(L.s(if (allShown) R.string.rc_select_none else R.string.rc_select_all)) }
    }

    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
        if (shown.isEmpty()) item {
            Text(L.s(R.string.wt_empty), Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(shown, key = { it.id }) { item ->
            val on = item.id in selected
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { selected = if (on) selected - item.id else selected + item.id }
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = on, onCheckedChange = { selected = if (on) selected - item.id else selected + item.id })
                RemoteThumb(item)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(item.label, Fmt.bytes(item.size), item.uploader).filter { !it.isNullOrBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.have) {
                        Text(L.s(R.string.rc_have), style = MaterialTheme.typography.labelSmall, color = Brand.Pink)
                    }
                }
            }
        }
    }

    val size = st.items.filter { it.id in selected }.sumOf { it.size }
    Button(
        enabled = selected.isNotEmpty(),
        onClick = { onReceive(selected) },
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth().height(50.dp),
    ) { Text(L.s(R.string.rc_receive, selected.size, Fmt.bytes(size) ?: "0 B")) }
    Spacer(Modifier.height(8.dp))
}

/** miniatura z drugiego telefonu; pod spodem znak rodzaju pliku, gdy okładki brak */
@Composable
private fun RemoteThumb(item: TransferClient.Item) {
    val audio = item.kind == "audio"
    val model: Any? = when {
        item.thumb.startsWith("http") -> item.thumb
        item.thumb.startsWith("/") -> produceState<ByteArray?>(null, item.thumb) { value = TransferClient.thumb(item.thumb) }.value
        else -> null
    }
    Box(
        Modifier
            .size(width = if (audio) 44.dp else 78.dp, height = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brand.gradient),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            when (item.kind) { "audio" -> Icons.Rounded.MusicNote; "image" -> Icons.Rounded.Image; else -> Icons.Rounded.Movie },
            null,
            Modifier.size(20.dp),
            tint = Color.White,
        )
        if (model != null) {
            AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun ColumnScope.ProgressStep(st: TransferClient.State, onClose: () -> Unit) {
    val done = st.phase == Phase.DONE
    Spacer(Modifier.height(16.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(SheetHeaderBrush)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (done) {
            Icon(Icons.Rounded.CheckCircle, null, Modifier.size(44.dp), tint = Brand.Pink)
            Spacer(Modifier.height(10.dp))
            Text(L.s(R.string.rc_done_title), style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(L.s(R.string.rc_done, st.received), style = MaterialTheme.typography.bodyMedium, color = Color(0xFFC9C9D6), textAlign = TextAlign.Center)
            if (st.failed > 0) {
                Spacer(Modifier.height(6.dp))
                Text(L.s(R.string.rc_done_failed, st.failed), style = MaterialTheme.typography.bodySmall, color = Color(0xFFFF8FA8), textAlign = TextAlign.Center)
            }
        } else {
            Text(L.s(R.string.rc_receiving, st.index, st.total), style = MaterialTheme.typography.bodyMedium, color = Color(0xFFC9C9D6))
            Spacer(Modifier.height(8.dp))
            Text(
                st.current ?: "",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            if (st.progress >= 0f) {
                LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth(), color = Brand.Pink)
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = Brand.Pink)
            }
            Spacer(Modifier.height(8.dp))
            Text(L.s(R.string.rc_keep_open), style = MaterialTheme.typography.bodySmall, color = Color(0xFFC9C9D6), textAlign = TextAlign.Center)
        }
    }
    Spacer(Modifier.weight(1f))
    if (done) {
        Button(onClick = { TransferClient.backToList() }, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text(L.s(R.string.rc_more))
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onClose, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text(L.s(R.string.close))
        }
    } else {
        OutlinedButton(onClick = { TransferClient.cancel() }, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text(L.s(R.string.rc_stop))
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun InfoCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, button: String, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onClick) { Text(button) }
        }
    }
}
