package com.slaytercitytv.slaytube.ui.settings

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import com.slaytercitytv.slaytube.data.CdaPremium
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.ui.components.SheetField
import com.slaytercitytv.slaytube.ui.components.SheetOption
import com.slaytercitytv.slaytube.ui.components.SlaySheet
import com.slaytercitytv.slaytube.data.LoginPreset
import com.slaytercitytv.slaytube.data.Network
import com.slaytercitytv.slaytube.engine.EngineHost
import com.slaytercitytv.slaytube.engine.InfoCache
import com.slaytercitytv.slaytube.util.L
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** nazwa kraju w języku apki, np. PL -> Polska */
fun countryName(code: String): String =
    Locale("", code).getDisplayCountry(Locale(L.language.ifBlank { Locale.getDefault().language }))
        .ifBlank { code }

fun countryLabel(code: String): String = when (code) {
    "" -> L.s(R.string.country_auto)
    "never" -> L.s(R.string.country_off)
    else -> countryName(code)
}

fun proxyLabel(mode: String): String = when (mode) {
    "all" -> L.s(R.string.proxy_all)
    "sites" -> L.s(R.string.proxy_sites)
    else -> L.s(R.string.proxy_off)
}

// --------------------------------------------------------------------------- konta

/** Ekran kont: CDA Premium na górze, zalogowane serwisy, kafelki do dodania nowego */
@Composable
fun AccountsDialog(onDismiss: () -> Unit, onLogin: (LoginPreset) -> Unit) {
    val accounts by Network.accounts.collectAsStateWithLifecycle()
    val cda by CdaPremium.account.collectAsStateWithLifecycle()
    var custom by remember { mutableStateOf<String?>(null) }
    var cdaDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (cdaDialog) CdaPremiumDialog(initialLogin = cda?.login.orEmpty(), initialRemember = cda?.remember ?: true) { cdaDialog = false }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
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
                    Text(L.s(R.string.accounts_screen_title), style = MaterialTheme.typography.headlineSmall)
                }
                Text(
                    L.s(R.string.accounts_screen_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                Spacer(Modifier.height(16.dp))
                CdaPremiumCard(
                    onLogin = { cdaDialog = true },
                    onLogout = {
                        CdaPremium.logout()
                        InfoCache.clear()
                        // silnik w tle trzyma token w pamięci, po wylogowaniu startuje od nowa
                        scope.launch { EngineHost.shutdown() }
                    },
                )

                if (accounts.isNotEmpty()) {
                    SectionLabel(L.s(R.string.accounts_mine))
                    accounts.forEach { a ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                        ) {
                            Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                SiteBadge(a.name, 40.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(a.name, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        L.s(R.string.accounts_since, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(a.savedAt))),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = {
                                    Network.removeAccount(a.domain)
                                    InfoCache.clear()
                                }) { Icon(Icons.AutoMirrored.Rounded.Logout, L.s(R.string.accounts_logout), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                }

                SectionLabel(L.s(R.string.accounts_add))
                val tiles = Network.presets.filter { p -> accounts.none { it.domain == p.domain } }
                // kafelki po 3 w rzędzie, ostatni to "Inna strona"
                val items: List<LoginPreset?> = tiles + listOf(null)
                items.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { p ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { if (p != null) onLogin(p) else custom = custom ?: "" },
                            ) {
                                Column(Modifier.padding(vertical = 12.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    SiteBadge(p?.name, 36.dp)
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        p?.name ?: L.s(R.string.accounts_other),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }

                val c = custom
                if (c != null) {
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = c,
                        onValueChange = { custom = it },
                        label = { Text(L.s(R.string.accounts_other_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    val domain = Network.domainOf(c)
                    Button(
                        onClick = { domain?.let { onLogin(LoginPreset(it, it, "https://$it/")) } },
                        enabled = domain != null,
                    ) { Text(L.s(R.string.accounts_next)) }
                }

                Spacer(Modifier.height(16.dp))
                Row(Modifier.padding(horizontal = 4.dp)) {
                    Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        L.s(R.string.accounts_privacy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
    )
}

/** karta CDA Premium: gradient w kolorach marki, niezależnie od motywu */
@Composable
private fun CdaPremiumCard(onLogin: () -> Unit, onLogout: () -> Unit) {
    val acc by CdaPremium.account.collectAsStateWithLifecycle()
    val white = Color.White
    val muted = Color(0xFFC9C9D6)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF3A0D1C), Color(0xFF261B4D))))
            .border(1.dp, Color(0xFF5A2A55), RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SiteBadge("CDA", 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(L.s(R.string.cda_section), style = MaterialTheme.typography.titleMedium, color = white)
                Text(L.s(R.string.cda_card_sub), style = MaterialTheme.typography.bodySmall, color = muted)
            }
            if (acc != null) {
                Text(
                    L.s(R.string.cda_active),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF2EE59D),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x262EE59D))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        val a = acc
        if (a == null) {
            Text(L.s(R.string.cda_section_sub), style = MaterialTheme.typography.bodySmall, color = muted)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onLogin, modifier = Modifier.fillMaxWidth()) { Text(L.s(R.string.cda_connect)) }
        } else {
            val until = remember(a) { CdaPremium.sessionValidUntil() }
            val expired = until < System.currentTimeMillis()
            Text(L.s(R.string.cda_logged_as, a.login), style = MaterialTheme.typography.bodyMedium, color = white)
            Spacer(Modifier.height(2.dp))
            Text(
                when {
                    a.remember -> L.s(R.string.cda_mode_remember)
                    expired -> L.s(R.string.cda_mode_expired)
                    else -> L.s(R.string.cda_mode_session, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(until)))
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (expired && !a.remember) Color(0xFFFF8FA8) else muted,
            )
            Spacer(Modifier.height(6.dp))
            Row {
                TextButton(onClick = onLogin) {
                    Text(L.s(if (expired && !a.remember) R.string.cda_login_again else R.string.cda_change), color = Color(0xFFFF4D8D))
                }
                TextButton(onClick = onLogout) { Text(L.s(R.string.accounts_logout), color = muted) }
            }
        }
    }
}

/** kolorowy kwadracik ze skrótem nazwy serwisu (bez logotypów firm) */
@Composable
private fun SiteBadge(name: String?, size: Dp) {
    val (label, color) = siteBadge(name)
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

private fun siteBadge(name: String?): Pair<String, Color> = when (name) {
    null -> "+" to Color(0xFF3A3A4A)
    "CDA" -> "CDA" to Color(0xFFFF2E63)
    "TVP VOD" -> "TVP" to Color(0xFF1D9BF0)
    "Vimeo" -> "Vi" to Color(0xFF1AB7EA)
    "Instagram" -> "IG" to Color(0xFFE1306C)
    "Facebook" -> "Fb" to Color(0xFF1877F2)
    "X" -> "X" to Color(0xFF333333)
    "TikTok" -> "Tt" to Color(0xFF222222)
    "Twitch" -> "Tw" to Color(0xFF9146FF)
    else -> {
        // własne strony: dwie pierwsze litery i kolor zależny od nazwy
        val palette = listOf(0xFF7C4DFF, 0xFF00A3C4, 0xFFE0861A, 0xFF2EA36B, 0xFFD4537E)
        name.filter { it.isLetterOrDigit() }.take(2).replaceFirstChar { it.uppercase() }.ifEmpty { "?" } to
            Color(palette[(name.hashCode() and 0x7fffffff) % palette.size])
    }
}

/** Logowanie do CDA Premium: panel od dołu w stylu karty CDA, z wyborem, czy zapamiętać hasło */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CdaPremiumDialog(initialLogin: String, initialRemember: Boolean, onDismiss: () -> Unit) {
    var login by remember { mutableStateOf(initialLogin) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var keepPassword by remember { mutableStateOf(initialRemember) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val muted = Color(0xFFC9C9D6)

    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
        ) {
            // nagłówek jak karta CDA Premium na ekranie Konta
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(listOf(Color(0xFF3A0D1C), Color(0xFF261B4D))))
                    .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 18.dp)
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 40.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF5A4A66))
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SiteBadge("CDA", 42.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(L.s(R.string.cda_connect), style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(L.s(R.string.cda_sheet_sub), style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                }
            }

            Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 20.dp)) {
                SheetField(
                    value = login,
                    onValueChange = { login = it; error = null },
                    label = L.s(R.string.cda_login_hint),
                    keyboardType = KeyboardType.Email,
                )
                Spacer(Modifier.height(8.dp))
                SheetField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    label = L.s(R.string.cda_password_hint),
                    keyboardType = KeyboardType.Password,
                    hidden = !showPassword,
                    trailing = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                L.s(if (showPassword) R.string.cda_hide_password else R.string.cda_show_password),
                            )
                        }
                    },
                )

                Text(
                    L.s(R.string.cda_after_login).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 2.dp, top = 18.dp, bottom = 8.dp),
                )
                SheetOption(keepPassword, L.s(R.string.cda_remember), L.s(R.string.cda_remember_sub)) { keepPassword = true }
                SheetOption(!keepPassword, L.s(R.string.cda_session_only), L.s(R.string.cda_session_only_sub)) { keepPassword = false }

                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    enabled = !busy && login.isNotBlank() && password.isNotEmpty(),
                    onClick = {
                        busy = true
                        scope.launch {
                            try {
                                CdaPremium.login(login, password, keepPassword)
                                InfoCache.clear()
                                EngineHost.shutdown()
                                sheetState.hide()
                                onDismiss()
                            } catch (e: CdaPremium.LoginFailed) {
                                error = L.s(if (e.wrongPassword) R.string.cda_wrong else R.string.cda_network)
                            } catch (e: Exception) {
                                error = L.s(R.string.cda_network)
                            } finally {
                                busy = false
                            }
                        }
                    },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    else Text(L.s(R.string.cda_login_button))
                }
                TextButton(
                    onClick = { scope.launch { sheetState.hide(); onDismiss() } },
                    enabled = !busy,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) { Text(L.s(R.string.cancel), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}


/**
 * Logowanie w zwykłej stronie serwisu. Hasło idzie prosto do serwisu,
 * apka zapisuje tylko ciasteczka sesji tej domeny.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginDialog(preset: LoginPreset, onFinished: (saved: Int) -> Unit, onCancel: () -> Unit) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, L.s(R.string.cancel)) }
                    Column(Modifier.weight(1f)) {
                        Text(L.s(R.string.login_title, preset.name), style = MaterialTheme.typography.titleMedium)
                        Text(
                            L.s(R.string.login_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = { onFinished(Network.saveAccount(preset.domain, preset.name, webView?.url)) },
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text(L.s(R.string.login_done)) }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            // bez znacznika "wv", część stron nie wpuszcza logowania z WebView
                            settings.userAgentString = settings.userAgentString
                                .replace("; wv", "")
                                .replace(Regex("""Version/\S+ """), "")
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    loading = false
                                }
                            }
                            loadUrl(preset.loginUrl)
                            webView = this
                        }
                    },
                    onRelease = { it.destroy() },
                )
            }
        }
    }
}

// --------------------------------------------------------------------------- proxy

@Composable
fun ProxyDialog(onDismiss: () -> Unit) {
    val cur = Network.current
    var mode by remember { mutableStateOf(cur.proxyMode) }
    var address by remember { mutableStateOf(cur.proxyUrl) }
    var sites by remember { mutableStateOf(cur.proxySites.joinToString(", ")) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val needsAddress = mode != "off"
    val validAddress = Network.isValidProxy(address)
    val canSave = !needsAddress || validAddress

    SlaySheet(title = L.s(R.string.proxy_title), icon = Icons.Rounded.VpnLock, onDismiss = onDismiss) { close ->
        Text(L.s(R.string.proxy_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        listOf("off", "all", "sites").forEach { m ->
            SheetOption(mode == m, proxyLabel(m)) { mode = m; result = null }
        }
        if (needsAddress) {
            Spacer(Modifier.height(10.dp))
            SheetField(
                value = address,
                onValueChange = { address = it.trim(); result = null },
                label = L.s(R.string.proxy_address),
                placeholder = L.s(R.string.proxy_address_hint),
                keyboardType = KeyboardType.Uri,
                isError = address.isNotEmpty() && !validAddress,
                supportingText = if (address.isNotEmpty() && !validAddress) L.s(R.string.proxy_invalid) else null,
            )
        }
        if (mode == "sites") {
            Spacer(Modifier.height(8.dp))
            SheetField(
                value = sites,
                onValueChange = { sites = it },
                label = L.s(R.string.proxy_sites_label),
                keyboardType = KeyboardType.Uri,
                singleLine = false,
                supportingText = L.s(R.string.proxy_sites_hint),
            )
        }
        Spacer(Modifier.height(12.dp))
        // test: z proxy (jak włączone) albo bez, pokazuje kraj, w którym widzą nas serwisy
        OutlinedButton(
            onClick = {
                testing = true
                result = null
                scope.launch {
                    val r = EngineHost.netTest(if (needsAddress) address else null)
                    testing = false
                    result = r.country?.let { L.s(R.string.net_result, countryName(it) + " ($it)") }
                        ?: L.s(R.string.net_failed)
                }
            },
            enabled = !testing && (!needsAddress || validAddress),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (testing) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(L.s(R.string.net_testing))
            } else {
                Text(L.s(R.string.net_test))
            }
        }
        result?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(14.dp))
        Button(
            enabled = canSave,
            onClick = {
                Network.update {
                    it.copy(
                        proxyMode = mode,
                        proxyUrl = address.trim(),
                        proxySites = Network.splitDomains(sites).ifEmpty { it.proxySites },
                    )
                }
                InfoCache.clear()
                close()
            },
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) { Text(L.s(R.string.save)) }
        TextButton(onClick = close, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(L.s(R.string.cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
