package com.slaytercitytv.slaytube.ui.library

import com.slaytercitytv.slaytube.data.LibraryScan
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Button
import com.slaytercitytv.slaytube.util.findActivity
import android.content.Context
import com.slaytercitytv.slaytube.ui.downloads.ClipBadge
import androidx.core.net.toUri
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.RingVolume
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.DownloadStore
import com.slaytercitytv.slaytube.data.Library
import com.slaytercitytv.slaytube.data.Playlist
import com.slaytercitytv.slaytube.data.PlaylistStore
import com.slaytercitytv.slaytube.data.Track
import com.slaytercitytv.slaytube.download.MediaSaver
import com.slaytercitytv.slaytube.ui.MainActivity
import com.slaytercitytv.slaytube.ui.MainViewModel
import com.slaytercitytv.slaytube.ui.components.GradientButton
import com.slaytercitytv.slaytube.ui.components.GradientIcon
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Wifi
import com.slaytercitytv.slaytube.ui.components.SlaySheet
import androidx.compose.material.icons.rounded.SwapHoriz
import com.slaytercitytv.slaytube.ui.components.Pill
import com.slaytercitytv.slaytube.ui.components.Thumbnail
import com.slaytercitytv.slaytube.ui.downloads.DownloadsScreen
import com.slaytercitytv.slaytube.ui.player.PlayerActivity
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.util.Fmt
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.Ringtones

// zakładki biblioteki (0 = Pobrane, MainActivity.LIBRARY_DOWNLOADS)
private const val TAB_VIDEOS = 1
private const val TAB_TRACKS = 2
private const val TAB_ARTISTS = 3
private const val TAB_ALBUMS = 4
private const val TAB_PLAYLISTS = 5

private data class Detail(val title: String, val subtitle: String?, val tracks: List<Track>, val playlistId: String? = null)

@Composable
fun LibraryScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val tasks by DownloadStore.tasks.collectAsStateWithLifecycle()
    val playlists by PlaylistStore.playlists.collectAsStateWithLifecycle()
    val tracks = remember(tasks) { Library.tracks(tasks) }
    val videos = remember(tasks) { Library.videos(tasks) }
    // playlisty trzymają i muzykę, i filmy
    val byId = remember(tracks, videos) { (tracks + videos).associateBy { it.id } }
    var detailKey by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var addTo by remember { mutableStateOf<List<Track>?>(null) }
    var deleteTrack by remember { mutableStateOf<Track?>(null) }
    var newPlaylist by remember { mutableStateOf(false) }
    var renamePlaylist by remember { mutableStateOf<Playlist?>(null) }
    var deletePlaylist by remember { mutableStateOf<Playlist?>(null) }

    // liczone na bieżąco, żeby lista łapała zmiany (usunięcie, dodanie do playlisty)
    val detail: Detail? = detailKey?.let { (type, key) ->
        when (type) {
            1 -> Library.artists(tracks).firstOrNull { it.name == key }?.let { Detail(it.name, L.q(R.plurals.tracks, it.tracks.size), it.tracks) }
            2 -> Library.albums(tracks).firstOrNull { it.name == key }?.let { Detail(it.name, it.artist, it.tracks) }
            3 -> playlists.firstOrNull { it.id == key }?.let { p ->
                val list = p.trackIds.mapNotNull { byId[it] }
                Detail(p.name, L.q(R.plurals.media_items, list.size), list, p.id)
            }
            else -> null
        }
    }
    BackHandler(enabled = detailKey != null) { detailKey = null }
    var showTransfer by remember { mutableStateOf(false) }
    var transferMode by remember { mutableStateOf(0) } // 1 udostępnianie, 2 odbieranie
    if (showTransfer) TransferChoice(onDismiss = { showTransfer = false }, onPick = { transferMode = it })
    if (transferMode == 1) TransferScreen(onDismiss = { transferMode = 0 })
    if (transferMode == 2) ReceiveScreen(onDismiss = { transferMode = 0 })

    // brakujące pliki z folderów SlayTube
    var scanAccess by remember { mutableStateOf(LibraryScan.hasAccess(context)) }
    var scanCard by remember { mutableStateOf(!scanAccess && !LibraryScan.cardDismissed(context)) }
    var scanAsked by remember { mutableStateOf(false) }
    val scanPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        scanAccess = LibraryScan.hasAccess(context)
        scanAsked = true
        if (scanAccess) scanCard = false
    }
    LaunchedEffect(scanAccess) {
        val added = LibraryScan.scan(context)
        if (added > 0) vm.toast(L.s(R.string.scan_added, added))
    }

    val actions = TrackActions(
        onAddToPlaylist = { addTo = listOf(it) },
        onRingtone = { t, type -> setTone(context, vm, t, type) },
        onShare = { share(context, it) },
        onDelete = { deleteTrack = it },
    )

    Column(Modifier.fillMaxSize()) {
        if (detail == null) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(L.s(R.string.library_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    // przesyłanie plików przez Wi-Fi: komputer albo drugi telefon
                    FilledTonalButton(onClick = { showTransfer = true }) {
                        Icon(Icons.Rounded.SwapHoriz, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(L.s(R.string.tr_button))
                    }
                }
                Text(
                    listOf(L.q(R.plurals.tracks, tracks.size), L.q(R.plurals.videos, videos.size), L.q(R.plurals.playlists, playlists.size)).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                if (scanCard) {
                    ScanCard(
                        onAllow = {
                            // po odmowie z "nie pytaj więcej" zostają ustawienia aplikacji
                            val blocked = scanAsked && context.findActivity()?.let { a ->
                                LibraryScan.permissions.none { a.shouldShowRequestPermissionRationale(it) }
                            } == true
                            if (blocked) {
                                context.startActivity(
                                    Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } else scanPermission.launch(LibraryScan.permissions.toTypedArray())
                        },
                        onDismiss = {
                            LibraryScan.dismissCard(context)
                            scanCard = false
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
            val labels = listOf(
                L.s(R.string.lib_downloads), L.s(R.string.lib_videos), L.s(R.string.lib_tracks),
                L.s(R.string.lib_artists), L.s(R.string.lib_albums), L.s(R.string.lib_playlists),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(labels.size) { i -> Pill(vm.libraryTab == i, { vm.libraryTab = i }, label = labels[i]) }
            }
            Spacer(Modifier.height(8.dp))
        }

        Box(Modifier.weight(1f)) {
            when {
                detail != null -> DetailList(
                    detail = detail,
                    actions = actions,
                    onBack = { detailKey = null },
                    onRemoveFromPlaylist = detail.playlistId?.let { id -> { t: Track -> PlaylistStore.remove(id, t.id) } },
                )
                vm.libraryTab == MainActivity.LIBRARY_DOWNLOADS -> DownloadsScreen(vm)
                vm.libraryTab == TAB_VIDEOS && videos.isEmpty() ->
                    EmptyLibrary(video = true) { vm.tab = MainActivity.TAB_HOME }
                vm.libraryTab == TAB_VIDEOS -> TrackList(videos, actions, header = { PlayButtons(videos) })
                tracks.isEmpty() && vm.libraryTab != TAB_PLAYLISTS -> EmptyLibrary { vm.tab = MainActivity.TAB_HOME }
                vm.libraryTab == TAB_TRACKS -> TrackList(tracks, actions, header = { PlayButtons(tracks) })
                vm.libraryTab == TAB_ARTISTS -> GroupList(
                    items = Library.artists(tracks).map { Triple(it.name, L.q(R.plurals.tracks, it.tracks.size), it.tracks.firstOrNull { t -> t.thumbnail != null }?.thumbnail) },
                    icon = Icons.Rounded.Person,
                    round = true,
                    onClick = { detailKey = 1 to it },
                )
                vm.libraryTab == TAB_ALBUMS -> AlbumGrid(Library.albums(tracks).map { Triple(it.name, it.artist, it.thumbnail) }) { detailKey = 2 to it }
                vm.libraryTab == TAB_PLAYLISTS -> PlaylistList(
                    playlists = playlists,
                    byId = byId,
                    onOpen = { detailKey = 3 to it.id },
                    onNew = { newPlaylist = true },
                    onRename = { renamePlaylist = it },
                    onDelete = { deletePlaylist = it },
                )
            }
        }
    }

    addTo?.let { list ->
        AlertDialog(
            onDismissRequest = { addTo = null },
            title = { Text(L.s(R.string.add_to_playlist)) },
            text = {
                Column {
                    playlists.forEach { p ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    PlaylistStore.add(p.id, list.map { it.id })
                                    vm.toast(L.s(R.string.added_to_playlist, p.name))
                                    addTo = null
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = Brand.Violet)
                            Spacer(Modifier.width(12.dp))
                            Text(p.name, Modifier.weight(1f))
                            Text("${p.trackIds.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (playlists.isEmpty()) {
                        Text(L.s(R.string.no_playlists), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { newPlaylist = true }) { Text(L.s(R.string.new_playlist)) } },
            dismissButton = { TextButton(onClick = { addTo = null }) { Text(L.s(R.string.cancel)) } },
        )
    }

    if (newPlaylist) {
        NameDialog(
            title = L.s(R.string.new_playlist),
            initial = "",
            onDismiss = { newPlaylist = false },
            onConfirm = { name ->
                val p = PlaylistStore.create(name)
                addTo?.let {
                    PlaylistStore.add(p.id, it.map { t -> t.id })
                    vm.toast(L.s(R.string.added_to_playlist, p.name))
                }
                addTo = null
                newPlaylist = false
            },
        )
    }

    renamePlaylist?.let { p ->
        NameDialog(
            title = L.s(R.string.rename_playlist),
            initial = p.name,
            onDismiss = { renamePlaylist = null },
            onConfirm = {
                PlaylistStore.rename(p.id, it)
                renamePlaylist = null
            },
        )
    }

    deletePlaylist?.let { p ->
        AlertDialog(
            onDismissRequest = { deletePlaylist = null },
            title = { Text(L.s(R.string.delete_playlist)) },
            text = { Text(L.s(R.string.delete_playlist_text, p.name)) },
            confirmButton = {
                TextButton(onClick = {
                    PlaylistStore.delete(p.id)
                    if (detailKey == 3 to p.id) detailKey = null
                    deletePlaylist = null
                }) { Text(L.s(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deletePlaylist = null }) { Text(L.s(R.string.cancel)) } },
        )
    }

    deleteTrack?.let { t ->
        AlertDialog(
            onDismissRequest = { deleteTrack = null },
            title = { Text(L.s(R.string.delete_title)) },
            text = { Text(L.s(R.string.delete_text, t.title)) },
            confirmButton = {
                TextButton(onClick = {
                    deleteTrackFile(context, t)
                    deleteTrack = null
                    vm.toast(L.s(R.string.deleted))
                }) { Text(L.s(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteTrack = null }) { Text(L.s(R.string.cancel)) } },
        )
    }
}

private class TrackActions(
    val onAddToPlaylist: (Track) -> Unit,
    val onRingtone: (Track, Int) -> Unit,
    val onShare: (Track) -> Unit,
    val onDelete: (Track) -> Unit,
)

@Composable
private fun PlayButtons(tracks: List<Track>) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GradientButton(
            text = L.s(R.string.play_all),
            icon = Icons.Rounded.PlayArrow,
            modifier = Modifier.weight(1f),
            enabled = tracks.isNotEmpty(),
        ) { PlayerActivity.startTracks(context, tracks, 0, shuffle = false) }
        OutlinedButton(
            onClick = { PlayerActivity.startTracks(context, tracks, tracks.indices.random(), shuffle = true) },
            enabled = tracks.isNotEmpty(),
            modifier = Modifier
                .weight(1f)
                .height(56.dp),
            shape = RoundedCornerShape(20.dp),
        ) {
            Icon(Icons.Rounded.Shuffle, null)
            Spacer(Modifier.width(8.dp))
            Text(L.s(R.string.shuffle))
        }
    }
}

@Composable
private fun TrackList(
    tracks: List<Track>,
    actions: TrackActions,
    header: (@Composable () -> Unit)? = null,
    onRemoveFromPlaylist: ((Track) -> Unit)? = null,
) {
    val context = LocalContext.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (header != null) item(key = "header") {
            header()
            Spacer(Modifier.height(10.dp))
        }
        itemsIndexed(tracks, key = { _, t -> t.id }) { i, t ->
            TrackRow(t, actions, onRemoveFromPlaylist) { PlayerActivity.startTracks(context, tracks, i, shuffle = false) }
        }
        if (tracks.isEmpty()) item(key = "empty") {
            Text(
                L.s(R.string.playlist_empty),
                Modifier.padding(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TrackRow(t: Track, actions: TrackActions, onRemoveFromPlaylist: ((Track) -> Unit)?, onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            if (t.isVideo) {
                if (t.thumbnail != null) {
                    Thumbnail(t.thumbnail, Modifier.size(width = 92.dp, height = 52.dp), corner = 10.dp)
                } else {
                    Box(
                        Modifier
                            .size(width = 92.dp, height = 52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Brand.gradient),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Movie, null) }
                }
            } else if (t.thumbnail != null) {
                Thumbnail(t.thumbnail, Modifier.size(52.dp), corner = 12.dp)
            } else {
                GradientIcon(Icons.Rounded.MusicNote, size = 52.dp)
            }
            if (t.clipped) ClipBadge(Modifier.align(Alignment.BottomEnd).padding(2.dp), size = 18.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(t.artist, t.duration?.let { Fmt.eta(it) }).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, L.s(R.string.cd_more)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                MenuItem(L.s(R.string.add_to_playlist), Icons.AutoMirrored.Rounded.PlaylistAdd) { menu = false; actions.onAddToPlaylist(t) }
                if (onRemoveFromPlaylist != null) {
                    MenuItem(L.s(R.string.remove_from_playlist), Icons.Rounded.RemoveCircleOutline) { menu = false; onRemoveFromPlaylist(t) }
                }
                if (!t.isVideo) {
                    HorizontalDivider()
                    MenuItem(L.s(R.string.set_ringtone), Icons.Rounded.RingVolume) { menu = false; actions.onRingtone(t, Ringtones.RINGTONE) }
                    MenuItem(L.s(R.string.set_alarm), Icons.Rounded.Alarm) { menu = false; actions.onRingtone(t, Ringtones.ALARM) }
                    MenuItem(L.s(R.string.set_notification), Icons.Rounded.Notifications) { menu = false; actions.onRingtone(t, Ringtones.NOTIFICATION) }
                }
                HorizontalDivider()
                MenuItem(L.s(R.string.share), Icons.Rounded.Share) { menu = false; actions.onShare(t) }
                MenuItem(L.s(R.string.delete_file), Icons.Rounded.Delete) { menu = false; actions.onDelete(t) }
            }
        }
    }
}

@Composable
private fun MenuItem(text: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)
}

@Composable
private fun DetailList(detail: Detail, actions: TrackActions, onBack: () -> Unit, onRemoveFromPlaylist: ((Track) -> Unit)?) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(start = 4.dp, end = 16.dp, top = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, L.s(R.string.cd_back)) }
            Column(Modifier.weight(1f)) {
                Text(detail.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                detail.subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        TrackList(detail.tracks, actions, header = { PlayButtons(detail.tracks) }, onRemoveFromPlaylist = onRemoveFromPlaylist)
    }
}

@Composable
private fun GroupList(items: List<Triple<String, String, String?>>, icon: ImageVector, round: Boolean, onClick: (String) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(items, key = { it.first }) { (name, sub, thumb) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onClick(name) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (thumb != null) {
                    Thumbnail(thumb, Modifier.size(52.dp).clip(if (round) CircleShape else RoundedCornerShape(12.dp)), corner = if (round) 26.dp else 12.dp)
                } else {
                    GradientIcon(icon, size = 52.dp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun AlbumGrid(albums: List<Triple<String, String, String?>>, onClick: (String) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(albums, key = { it.first }) { (name, artist, thumb) ->
            Column(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onClick(name) }
                    .padding(4.dp)
            ) {
                if (thumb != null) {
                    Thumbnail(thumb, Modifier.fillMaxWidth().aspectRatio(1f), corner = 16.dp)
                } else {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brand.gradient),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Album, null, Modifier.size(48.dp)) }
                }
                Spacer(Modifier.height(6.dp))
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PlaylistList(
    playlists: List<Playlist>,
    byId: Map<String, Track>,
    onOpen: (Playlist) -> Unit,
    onNew: () -> Unit,
    onRename: (Playlist) -> Unit,
    onDelete: (Playlist) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item(key = "new") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onNew)
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GradientIcon(Icons.Rounded.Add, size = 52.dp, brush = Brand.cool)
                Spacer(Modifier.width(12.dp))
                Text(L.s(R.string.new_playlist), style = MaterialTheme.typography.titleSmall)
            }
        }
        items(playlists, key = { it.id }) { p ->
            var menu by remember { mutableStateOf(false) }
            val count = p.trackIds.count { it in byId }
            val thumb = p.trackIds.firstNotNullOfOrNull { byId[it]?.thumbnail }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onOpen(p) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (thumb != null) Thumbnail(thumb, Modifier.size(52.dp), corner = 12.dp)
                else GradientIcon(Icons.AutoMirrored.Rounded.QueueMusic, size = 52.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(L.q(R.plurals.media_items, count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, L.s(R.string.cd_more)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        MenuItem(L.s(R.string.rename_playlist), Icons.Rounded.Edit) { menu = false; onRename(p) }
                        MenuItem(L.s(R.string.delete_playlist), Icons.Rounded.Delete) { menu = false; onDelete(p) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                singleLine = true,
                label = { Text(L.s(R.string.playlist_name)) },
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.ifBlank { L.s(R.string.playlist_default_name) }) }) { Text(L.s(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.s(R.string.cancel)) } },
    )
}

@Composable
private fun EmptyLibrary(video: Boolean = false, onExplore: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GradientIcon(if (video) Icons.Rounded.Movie else Icons.Rounded.LibraryMusic, size = 72.dp)
        Spacer(Modifier.height(16.dp))
        Text(L.s(if (video) R.string.videos_empty else R.string.library_empty), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            L.s(if (video) R.string.videos_empty_sub else R.string.library_empty_sub),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Surface(onClick = onExplore, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(L.s(R.string.empty_action), Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
        }
    }
}

private fun setTone(context: Context, vm: MainViewModel, t: Track, type: Int) {
    if (!Ringtones.canWrite(context)) {
        vm.toast(L.s(R.string.ringtone_permission))
        Ringtones.requestPermission(context)
        return
    }
    val ok = Ringtones.set(context, t.uri, type)
    vm.toast(
        if (!ok) L.s(R.string.ringtone_failed) else when (type) {
            Ringtones.ALARM -> L.s(R.string.alarm_set, t.title)
            Ringtones.NOTIFICATION -> L.s(R.string.notification_set, t.title)
            else -> L.s(R.string.ringtone_set, t.title)
        }
    )
}

private fun share(context: Context, t: Track) {
    val i = Intent(Intent.ACTION_SEND)
        .setType(t.mime)
        .putExtra(Intent.EXTRA_STREAM, t.uri.toUri())
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(i, L.s(R.string.share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun deleteTrackFile(context: Context, t: Track) {
    val task = DownloadStore.tasks.value.firstOrNull { it.id == t.taskId } ?: return
    val file = task.outputs.firstOrNull { it.uri == t.uri } ?: return
    MediaSaver.delete(context, listOf(file))
    val rest = task.outputs - file
    if (rest.isEmpty()) DownloadStore.remove(task.id)
    else DownloadStore.update(task.id, persist = true) { it.copy(outputs = rest) }
}

/** co zrobić z przesyłaniem: udostępnić ten telefon czy odebrać z drugiego */
@Composable
private fun TransferChoice(onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    SlaySheet(title = L.s(R.string.tr_title), icon = Icons.Rounded.SwapHoriz, onDismiss = onDismiss) { close ->
        ChoiceRow(Icons.Rounded.Wifi, L.s(R.string.tr_menu_share), L.s(R.string.tr_menu_share_sub)) { onPick(1); close() }
        ChoiceRow(Icons.Rounded.PhoneAndroid, L.s(R.string.tr_menu_receive), L.s(R.string.tr_menu_receive_sub)) { onPick(2); close() }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ChoiceRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            GradientIcon(icon, size = 42.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(2.dp))
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** prośba o dostęp do plików pobranych przed ponowną instalacją */
@Composable
private fun ScanCard(onAllow: () -> Unit, onDismiss: () -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.FolderOpen, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(L.s(R.string.scan_title), style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(4.dp))
            Text(L.s(R.string.scan_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onAllow) { Text(L.s(R.string.scan_allow)) }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onDismiss) { Text(L.s(R.string.scan_later)) }
            }
        }
    }
}
