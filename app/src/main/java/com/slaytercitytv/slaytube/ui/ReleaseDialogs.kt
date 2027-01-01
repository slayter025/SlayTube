package com.slaytercitytv.slaytube.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import com.slaytercitytv.slaytube.util.LastReport
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.ui.components.SheetHandle
import com.slaytercitytv.slaytube.ui.components.SlayBottomSheet
import com.slaytercitytv.slaytube.ui.components.AppLogo
import com.slaytercitytv.slaytube.ui.components.GradientButton
import com.slaytercitytv.slaytube.ui.theme.Brand
import com.slaytercitytv.slaytube.ui.theme.gradient
import com.slaytercitytv.slaytube.update.AppRelease
import com.slaytercitytv.slaytube.update.AppUpdater
import com.slaytercitytv.slaytube.update.UpdateState
import com.slaytercitytv.slaytube.util.AppConfig
import com.slaytercitytv.slaytube.util.Fmt
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.ReportRequest
import com.slaytercitytv.slaytube.util.Reports
import kotlinx.coroutines.launch

/** Okno nowej wersji: changelog, pobieranie z postępem, instalacja */
@Composable
fun UpdateDialog(release: AppRelease, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by AppUpdater.state.collectAsStateWithLifecycle()
    val shape = RoundedCornerShape(28.dp)
    SlayBottomSheet(onDismiss = onDismiss, dismissable = state !is UpdateState.Downloading) { _ ->
        run {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 22.dp)
                .animateContentSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SheetHandle(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(16.dp))
            AppLogo(size = 64.dp)
            Spacer(Modifier.height(12.dp))
            Text(
                L.s(R.string.update_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                L.s(R.string.update_version, release.version),
                style = MaterialTheme.typography.headlineSmall.gradient(),
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                L.s(R.string.update_current, AppConfig.versionName(context)) +
                    if (release.apkSize > 0) " • " + (Fmt.bytes(release.apkSize) ?: "") else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (release.notes.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    L.s(R.string.update_changes),
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(6.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(cleanMarkdown(localizedNotes(release.notes, L.language)), style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(18.dp))
            when (val s = state) {
                is UpdateState.Downloading -> {
                    LinearProgressIndicator(
                        progress = { s.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Brand.Pink,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        L.s(R.string.update_downloading, (s.progress * 100).toInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is UpdateState.Ready -> {
                    if (!AppUpdater.canInstall(context)) {
                        Text(
                            L.s(R.string.update_permission),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    GradientButton(
                        text = L.s(R.string.update_install),
                        icon = Icons.Rounded.SystemUpdate,
                        modifier = Modifier.fillMaxWidth(),
                    ) { AppUpdater.install(context, s.file) }
                }
                else -> {
                    if (s is UpdateState.Failed) {
                        Text(
                            L.s(R.string.update_failed, s.message),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    GradientButton(
                        text = L.s(R.string.update_now),
                        subtitle = release.apkName,
                        icon = Icons.Rounded.SystemUpdate,
                        modifier = Modifier.fillMaxWidth(),
                    ) { scope.launch { AppUpdater.download(context, release) } }
                }
            }
            if (state !is UpdateState.Downloading) {
                TextButton(onClick = onDismiss) { Text(L.s(R.string.update_later)) }
            }
        }
        }
    }
}

private val Brush3 = androidx.compose.ui.graphics.Brush.linearGradient(listOf(Brand.Pink, Brand.Violet, Brand.Cyan))

/** sekcja notatek z flagą języka aplikacji, potem EN, potem pierwsza */
internal fun localizedNotes(md: String, lang: String): String {
    val flags = mapOf("🇵🇱" to "pl", "🇬🇧" to "en", "🇺🇸" to "en", "🇪🇸" to "es")
    val sections = linkedMapOf<String, StringBuilder>()
    var current: StringBuilder? = null
    for (line in md.lines()) {
        val t = line.trim()
        val code = if (t.startsWith("#")) flags.entries.firstOrNull { t.contains(it.key) }?.value else null
        when {
            code != null -> current = sections.getOrPut(code) { StringBuilder() }
            t == "---" || t == "***" -> current = null // --- kończy sekcję
            current != null -> current.appendLine(line)
        }
    }
    if (sections.isEmpty()) return md
    val pick = sections[lang] ?: sections["en"] ?: sections.values.first()
    return pick.toString().trim()
}

/** changelog z GitHuba to markdown, pokazuję jako zwykły tekst */
private fun cleanMarkdown(md: String): String = md.lines().joinToString("\n") { line ->
    line.trimEnd()
        .replace(Regex("^#{1,6}\\s*"), "")
        .replace(Regex("^\\s*[-*]\\s+"), "• ")
        .replace("**", "")
        .replace("__", "")
        .replace(Regex("`([^`]*)`"), "$1")
        .replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1")
}.trim()

/** pytanie po crashu przy następnym starcie */
@Composable
fun CrashPromptDialog(onReport: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Warning, null, tint = Brand.Amber) },
        title = { Text(L.s(R.string.crash_title)) },
        text = { Text(L.s(R.string.crash_text)) },
        confirmButton = { TextButton(onClick = onReport) { Text(L.s(R.string.crash_report)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.s(R.string.support_later)) } },
    )
}

/** Zgłoszenie problemu: opis, dane techniczne, wysyłka mailem */
@Composable
fun ReportDialog(request: ReportRequest, onDismiss: () -> Unit, onToast: (String) -> Unit) {
    val context = LocalContext.current
    var description by remember { mutableStateOf(request.description) }
    // każde zamknięcie zapisuje raport z opisem, żeby dało się wrócić z Ustawień
    val close = {
        if (request.kind != ReportRequest.Kind.GENERAL) {
            val last = LastReport.load(context)
            val same = last != null && last.kind == request.kind && last.error == request.error && last.url == request.url
            when {
                // ten sam błąd: dopisz opis, zostaw czas i pełny log
                same -> LastReport.save(context, last.copy(description = description))
                // stary błąd z listy pobrań nie nadpisuje nowszego
                (last?.time ?: 0L) <= request.time -> LastReport.save(context, request.copy(description = description))
            }
        }
        onDismiss()
    }
    var includeTech by remember { mutableStateOf(true) }
    var includeUrl by remember { mutableStateOf(true) }
    var showPreview by remember { mutableStateOf(false) }
    val subject = remember(request) { Reports.subject(context, request) }
    val body = Reports.body(context, request, description, includeTech, includeUrl)
    val shape = RoundedCornerShape(28.dp)

    SlayBottomSheet(onDismiss = close) { _ ->
        run {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp)
        ) {
            SheetHandle(Modifier.align(Alignment.CenterHorizontally), color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brand.gradient),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.BugReport, null, tint = androidx.compose.ui.graphics.Color.White) }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(L.s(R.string.report_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        L.s(R.string.report_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (request.kind != ReportRequest.Kind.GENERAL) {
                Spacer(Modifier.height(10.dp))
                Text(
                    L.s(R.string.report_captured, java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(request.time))),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            request.error?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    it.lineSequence().firstOrNull().orEmpty(),
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f))
                        .padding(10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    maxLines = 3,
                )
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(2000) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(L.s(R.string.report_what)) },
                placeholder = { Text(L.s(R.string.report_what_hint)) },
                minLines = 3,
                maxLines = 6,
            )
            Spacer(Modifier.height(8.dp))
            SwitchLine(L.s(R.string.report_include_tech), includeTech) { includeTech = it }
            if (request.url != null) {
                SwitchLine(L.s(R.string.report_include_url), includeUrl && includeTech, enabled = includeTech) { includeUrl = it }
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showPreview = !showPreview }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(L.s(R.string.report_preview), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Icon(if (showPreview) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.primary)
            }
            if (showPreview) {
                Text(
                    "$subject\n\n$body".take(3000),
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(14.dp))
            GradientButton(
                text = L.s(R.string.report_send_email),
                icon = Icons.Rounded.Email,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (Reports.sendEmail(context, subject, body)) close()
                else onToast(L.s(R.string.report_no_mail_app))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { Reports.share(context, subject, body); close() },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(L.s(R.string.share), maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        Reports.copy(context, subject, body)
                        onToast(L.s(R.string.report_copied))
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(L.s(R.string.report_copy), maxLines = 1)
                }
            }
            TextButton(onClick = close, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(L.s(R.string.close))
            }
        }
        }
    }
}

@Composable
private fun SwitchLine(text: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text, Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/** pytanie przed aktualizacją silnika, gdy użytkownik włączył tę opcję */
@Composable
fun EngineUpdateDialog(version: String, onToast: (String) -> Unit, onDismiss: () -> Unit) {
    com.slaytercitytv.slaytube.ui.components.SlaySheet(
        title = L.s(R.string.engine_offer_title),
        icon = Icons.Rounded.SystemUpdate,
        onDismiss = onDismiss,
    ) { close ->
        Text(L.s(R.string.engine_offer_text, version), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        androidx.compose.material3.Button(
            onClick = {
                com.slaytercitytv.slaytube.engine.Engine.updateInBackground(onToast)
                close()
            },
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) { Text(L.s(R.string.engine_offer_update)) }
        TextButton(onClick = close, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(L.s(R.string.engine_offer_later), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
