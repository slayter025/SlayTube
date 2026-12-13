package com.slaytercitytv.slaytube.ui.settings

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slaytercitytv.slaytube.R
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

/** Lista zalogowanych serwisów + dodawanie nowego */
@Composable
fun AccountsDialog(onDismiss: () -> Unit, onLogin: (LoginPreset) -> Unit) {
    val accounts by Network.accounts.collectAsStateWithLifecycle()
    var custom by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.AccountCircle, null) },
        title = { Text(L.s(R.string.accounts_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(L.s(R.string.accounts_intro), style = MaterialTheme.typography.bodyMedium)

                if (accounts.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text(L.s(R.string.accounts_saved), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    accounts.forEach { a ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(a.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    L.s(R.string.accounts_since, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(a.savedAt))),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = {
                                Network.removeAccount(a.domain)
                                InfoCache.clear()
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(L.s(R.string.accounts_logout))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text(L.s(R.string.accounts_add), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Network.presets.filter { p -> accounts.none { it.domain == p.domain } }.forEach { p ->
                        Chip(p.name) { onLogin(p) }
                    }
                    Chip(L.s(R.string.accounts_other)) { custom = "" }
                }

                val c = custom
                if (c != null) {
                    Spacer(Modifier.height(12.dp))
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
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(L.s(R.string.close)) } },
    )
}

@Composable
private fun Chip(text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelLarge)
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

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.VpnLock, null) },
        title = { Text(L.s(R.string.proxy_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(L.s(R.string.proxy_intro), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                listOf("off", "all", "sites").forEach { m ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { mode = m; result = null },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = mode == m, onClick = { mode = m; result = null })
                        Text(proxyLabel(m), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (needsAddress) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it.trim(); result = null },
                        label = { Text(L.s(R.string.proxy_address)) },
                        placeholder = { Text(L.s(R.string.proxy_address_hint)) },
                        singleLine = true,
                        isError = address.isNotEmpty() && !validAddress,
                        supportingText = if (address.isNotEmpty() && !validAddress) {
                            { Text(L.s(R.string.proxy_invalid)) }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (mode == "sites") {
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = sites,
                        onValueChange = { sites = it },
                        label = { Text(L.s(R.string.proxy_sites_label)) },
                        supportingText = { Text(L.s(R.string.proxy_sites_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(10.dp))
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
            }
        },
        confirmButton = {
            TextButton(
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
                    onDismiss()
                },
            ) { Text(L.s(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.s(R.string.cancel)) } },
    )
}
