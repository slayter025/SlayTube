package com.slaytercitytv.slaytube.ui

import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.R
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.update.AppUpdater
import com.slaytercitytv.slaytube.util.CrashReporter
import com.slaytercitytv.slaytube.util.ReportRequest
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import android.content.Intent
import android.net.Uri
import com.slaytercitytv.slaytube.data.SubscriptionStore
import com.slaytercitytv.slaytube.data.SupportPrompt
import com.slaytercitytv.slaytube.ui.feed.FeedScreen
import com.slaytercitytv.slaytube.ui.library.LibraryScreen
import com.slaytercitytv.slaytube.ui.theme.Brand
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slaytercitytv.slaytube.data.DownloadStore
import com.slaytercitytv.slaytube.ui.browser.BrowserScreen
import com.slaytercitytv.slaytube.ui.home.HomeScreen
import com.slaytercitytv.slaytube.ui.settings.SettingsScreen
import com.slaytercitytv.slaytube.ui.sheet.DownloadSheet

private data class Dest(val label: String, val icon: ImageVector)

private fun destinations() = listOf(
    Dest(L.s(R.string.nav_explore), Icons.Rounded.Explore),
    Dest(L.s(R.string.nav_browser), Icons.Rounded.Public),
    Dest(L.s(R.string.nav_new), Icons.Rounded.NotificationsActive),
    Dest(L.s(R.string.nav_library), Icons.Rounded.LibraryMusic),
    Dest(L.s(R.string.nav_settings), Icons.Rounded.Tune),
)

@Composable
fun AppRoot(vm: MainViewModel) {
    val snackbar = remember { SnackbarHostState() }
    val tasks by DownloadStore.tasks.collectAsStateWithLifecycle()
    val activeCount = tasks.count { it.status.isActive }
    val feed by SubscriptionStore.feed.collectAsStateWithLifecycle()
    val newCount = feed.count { it.isNew }
    val subs by SubscriptionStore.subscriptions.collectAsStateWithLifecycle()
    val supportPending by SupportPrompt.pending.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var browserOpened by rememberSaveable { mutableStateOf(false) }
    if (vm.tab == MainActivity.TAB_BROWSER) browserOpened = true

    LaunchedEffect(Unit) {
        vm.events.collect { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(vm.browserRequest) {
        if (vm.browserRequest != null) vm.tab = 1
    }

    val settings by Settings.state.collectAsStateWithLifecycle()
    val drawerMode = settings.navStyle == "drawer"
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val dests = destinations().mapIndexed { i, d ->
        NavDest(
            d.label, d.icon,
            badge = when (i) {
                MainActivity.TAB_NEW -> newCount
                MainActivity.TAB_LIBRARY -> activeCount
                else -> 0
            },
            badgeColor = if (i == MainActivity.TAB_NEW) Brand.Violet else Brand.Red,
        )
    }
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }
    LaunchedEffect(drawerMode) {
        vm.openDrawer = if (drawerMode) ({ scope.launch { drawerState.open() } }) else null
    }

    val scaffold: @Composable () -> Unit = {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (drawerMode && vm.tab != MainActivity.TAB_HOME) {
                SlayTopBar(newCount + activeCount) { scope.launch { drawerState.open() } }
            }
        },
        bottomBar = {
            if (!drawerMode) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                destinations().forEachIndexed { index, d ->
                    NavigationBarItem(
                        selected = vm.tab == index,
                        onClick = { vm.tab = index },
                        icon = {
                            val badge = dests[index].badge
                            if (badge > 0) {
                                BadgedBox(badge = {
                                    Badge(containerColor = dests[index].badgeColor) {
                                        Text(if (badge > 99) "99+" else "$badge")
                                    }
                                }) { Icon(d.icon, d.label) }
                            } else {
                                Icon(d.icon, d.label)
                            }
                        },
                        label = {
                            Text(
                                d.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (vm.tab == index) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { padding ->
      Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Przeglądarka zostaje w pamięci, żeby nie tracić strony przy zmianie zakładek
            if (browserOpened) {
                BrowserScreen(vm = vm, visible = vm.tab == 1)
            }
            if (vm.tab != 1) {
                AnimatedContent(
                    targetState = vm.tab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "tabs",
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) { tab ->
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        when (tab) {
                            MainActivity.TAB_HOME -> HomeScreen(vm)
                            MainActivity.TAB_NEW -> FeedScreen(vm)
                            MainActivity.TAB_LIBRARY -> LibraryScreen(vm)
                            MainActivity.TAB_SETTINGS -> SettingsScreen(vm)
                            else -> Unit
                        }
                    }
                }
            }
        }
            // Pasek przy lewej krawędzi: przeciągnięcie w prawo otwiera menu (też nad przeglądarką)
        if (drawerMode) {
            Box(
                Modifier
                    .padding(top = 140.dp)
                    .width(28.dp)
                    .height(320.dp)
                    .systemGestureExclusion()
                    .pointerInput(Unit) {
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = 0f },
                            onHorizontalDrag = { change, amount ->
                                total += amount
                                change.consume()
                                if (total > 40f && !drawerState.isOpen) scope.launch { drawerState.open() }
                            },
                        )
                    }
            )
        }
    }
    }
    }

    if (drawerMode) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = drawerState.isOpen || vm.tab != MainActivity.TAB_BROWSER,
            scrimColor = Color.Black.copy(alpha = 0.5f),
            drawerContent = {
                SlayDrawer(
                    dests = dests,
                    selected = vm.tab,
                    onSelect = { i ->
                        vm.tab = i
                        scope.launch { drawerState.close() }
                    },
                    onSupport = {
                        scope.launch { drawerState.close() }
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://buycoffee.to/slayter")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                )
            },
        ) { scaffold() }
    } else {
        scaffold()
    }

    vm.sheet?.let { state ->
        DownloadSheet(
            state = state,
            onDismiss = vm::closeSheet,
            onRetry = vm::loadInfo,
            onDownload = { spec, scheduled -> vm.download(spec, scheduled) },
            onStream = vm::stream,
            subscribed = state.info?.channelUrl?.let { u -> subs.any { it.url.trimEnd('/') == u.trimEnd('/') } } == true,
            onSubscribe = state.info?.channelUrl?.let { url -> { vm.subscribe(url) } },
        )
    }

    // Aktualizacje aplikacji (raz na dobę) i zgłoszenie po ostatniej awarii
    val updatePrompt by AppUpdater.prompt.collectAsStateWithLifecycle()
    var crashLog by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        crashLog = CrashReporter.pending(context)
        AppUpdater.autoCheck(context)
    }
    crashLog?.let { log ->
        CrashPromptDialog(
            onReport = {
                CrashReporter.clear(context)
                crashLog = null
                vm.report = ReportRequest(ReportRequest.Kind.CRASH, error = log.lineSequence().drop(1).firstOrNull(), log = log)
            },
            onDismiss = {
                CrashReporter.clear(context)
                crashLog = null
            },
        )
    }
    vm.report?.let { r ->
        ReportDialog(r, onDismiss = { vm.report = null }, onToast = { vm.toast(it) })
    }
    updatePrompt?.let { rel ->
        UpdateDialog(rel) { AppUpdater.dismissPrompt() }
    }

    if (supportPending && updatePrompt == null && crashLog == null && vm.report == null) {
        SupportDialog(
            onSupport = {
                SupportPrompt.dismiss()
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://buycoffee.to/slayter")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            },
            onLater = { SupportPrompt.dismiss() },
        )
    }
}
