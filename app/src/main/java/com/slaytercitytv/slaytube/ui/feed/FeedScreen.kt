package com.slaytercitytv.slaytube.ui.feed

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.FeedItem
import com.slaytercitytv.slaytube.data.SearchItem
import com.slaytercitytv.slaytube.data.Subscription
import com.slaytercitytv.slaytube.data.SubscriptionStore
import com.slaytercitytv.slaytube.ui.MainViewModel
import com.slaytercitytv.slaytube.ui.components.GradientIcon
import com.slaytercitytv.slaytube.ui.components.Thumbnail
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.util.Fmt
import com.slaytercitytv.slaytube.util.L

@Composable
fun FeedScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val subs by SubscriptionStore.subscriptions.collectAsStateWithLifecycle()
    val feed by SubscriptionStore.feed.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var manage by remember { mutableStateOf<Subscription?>(null) }

    // Po wyjściu z zakładki nowości są oznaczane jako obejrzane (kropki widać do końca wizyty)
    DisposableEffect(Unit) { onDispose { SubscriptionStore.markAllSeen() } }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Row(
                Modifier.padding(start = 16.dp, end = 8.dp, top = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(L.s(R.string.feed_title), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        L.q(R.plurals.channels, subs.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (subs.isNotEmpty()) {
                    IconButton(onClick = { vm.refreshFeed() }, enabled = !vm.feedRefreshing) {
                        if (vm.feedRefreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Rounded.Refresh, L.s(R.string.refresh))
                    }
                }
                IconButton(onClick = { adding = true }) { Icon(Icons.Rounded.Add, L.s(R.string.add_channel)) }
            }
        }

        if (subs.isNotEmpty()) {
            item(key = "subs") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(subs, key = { it.url }) { s ->
                        Column(
                            Modifier
                                .width(72.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { manage = s },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box {
                                Avatar(s.avatar, 60)
                                if (s.autoMode != "none") {
                                    Box(
                                        Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Brand.Violet),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            if (s.autoMode == "audio") Icons.Rounded.MusicNote else Icons.Rounded.Movie,
                                            null, Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(s.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        if (subs.isEmpty()) {
            item(key = "empty") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(40.dp))
                    GradientIcon(Icons.Rounded.NotificationsActive, size = 72.dp)
                    Spacer(Modifier.height(16.dp))
                    Text(L.s(R.string.feed_empty), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        L.s(R.string.feed_empty_sub),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Surface(onClick = { adding = true }, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primary) {
                        Text(L.s(R.string.add_channel), Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
                    }
                }
            }
        } else if (feed.isEmpty()) {
            item(key = "nofeed") {
                Text(
                    L.s(R.string.feed_no_videos),
                    Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(feed, key = { "f_" + it.id }) { f ->
            FeedCard(
                f,
                onOpen = {
                    vm.openSheet(
                        f.url,
                        SearchItem(
                            id = f.id, url = f.url, title = f.title, channel = f.channel,
                            duration = f.duration, thumbnail = f.thumbnail, viewCount = null,
                        )
                    )
                },
                onDismiss = { SubscriptionStore.removeFromFeed(f.id) },
            )
        }
    }

    if (adding) {
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!vm.subscribing) adding = false },
            title = { Text(L.s(R.string.add_channel)) },
            text = {
                Column {
                    Text(
                        L.s(R.string.add_channel_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        singleLine = true,
                        placeholder = { Text("@SlayterCityTV") },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { vm.subscribe(url) { adding = false } },
                    enabled = url.isNotBlank() && !vm.subscribing,
                ) {
                    if (vm.subscribing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(L.s(R.string.action_subscribe))
                }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(L.s(R.string.cancel)) } },
        )
    }

    manage?.let { s ->
        val current = subs.firstOrNull { it.url == s.url } ?: s
        AlertDialog(
            onDismissRequest = { manage = null },
            icon = { Avatar(current.avatar, 56) },
            title = { Text(current.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column {
                    Text(L.s(R.string.auto_download), style = MaterialTheme.typography.titleSmall)
                    Text(
                        L.s(R.string.auto_download_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    listOf(
                        "none" to L.s(R.string.auto_none),
                        "audio" to L.s(R.string.auto_audio),
                        "video" to L.s(R.string.auto_video),
                    ).forEach { (mode, label) ->
                        val sel = current.autoMode == mode
                        Surface(
                            onClick = { SubscriptionStore.setAutoMode(current.url, mode) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = if (sel) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                        ) {
                            Text(label, Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { manage = null }) { Text(L.s(R.string.close)) } },
            dismissButton = {
                TextButton(onClick = {
                    SubscriptionStore.unsubscribe(current.url)
                    SubscriptionStore.schedule(context)
                    manage = null
                    vm.toast(L.s(R.string.unsubscribed_toast, current.name))
                }) {
                    Icon(Icons.Rounded.NotificationsOff, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text(L.s(R.string.unsubscribe), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
}

@Composable
private fun Avatar(url: String?, sizeDp: Int) {
    if (url.isNullOrBlank()) {
        Box(
            Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(Brand.gradient),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Person, null) }
    } else {
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
    }
}

@Composable
private fun FeedCard(f: FeedItem, onOpen: () -> Unit, onDismiss: () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onOpen)
    ) {
        Box {
            Thumbnail(
                f.thumbnail,
                Modifier
                    .fillMaxWidth()
                    .height(190.dp),
                duration = f.duration?.let { Fmt.eta(it) },
                corner = 0.dp,
                badge = if (f.isNew) L.s(R.string.badge_new) else null,
            )
        }
        Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(f.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(f.channel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onOpen) { Icon(Icons.Rounded.Download, L.s(R.string.action_download), tint = MaterialTheme.colorScheme.primary) }
            IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, L.s(R.string.cd_hide), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
