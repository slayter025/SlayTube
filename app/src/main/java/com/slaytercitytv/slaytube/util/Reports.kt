package com.slaytercitytv.slaytube.util

import android.content.ClipData
import androidx.core.net.toUri
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.engine.Engine
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Stałe publicznego wydania. */
object AppConfig {
    const val GITHUB_REPO = "slayter025/SlayTube"
    const val GITHUB_URL = "https://github.com/$GITHUB_REPO"
    const val SUPPORT_EMAIL = "slayter025@gmail.com"
    const val DONATE_URL = "https://buycoffee.to/slayter"

    fun versionName(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"

    fun versionCode(context: Context): Long =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode }.getOrDefault(0L)
}

/** Logi nieudanych pobrań (ostatnie linie silnika), dołączane do zgłoszeń. */
object ErrorLogs {
    private fun dir(context: Context) = File(context.filesDir, "logs").apply { mkdirs() }

    fun save(context: Context, id: String, text: String) {
        runCatching {
            val d = dir(context)
            File(d, "$id.txt").writeText(text.takeLast(60_000))
            // Trzymamy tylko 30 najnowszych logów
            d.listFiles()?.sortedByDescending { it.lastModified() }?.drop(30)?.forEach { it.delete() }
        }
    }

    fun read(context: Context, id: String): String? =
        runCatching { File(dir(context), "$id.txt").takeIf { it.exists() }?.readText() }.getOrNull()
}

/** Zapisuje szczegóły awarii do pliku, żeby przy następnym starcie zaproponować zgłoszenie. */
object CrashReporter {
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val text = "[$stamp] thread=${thread.name}\n${sw.toString().take(40_000)}"
                File(app.filesDir, FILE).writeText(text)
                LastReport.save(app, ReportRequest(ReportRequest.Kind.CRASH, error = error.toString().take(300), log = text))
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun pending(context: Context): String? =
        runCatching { File(context.filesDir, FILE).takeIf { it.exists() }?.readText() }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE).delete() }
    }
}

/** Dane do zgłoszenia problemu. */
data class ReportRequest(
    val kind: Kind,
    val error: String? = null,
    val url: String? = null,
    val format: String? = null,
    val log: String? = null,
    val description: String = "",
    val time: Long = System.currentTimeMillis(),
) {
    enum class Kind { GENERAL, DOWNLOAD, CRASH }
}

/**
 * Ostatni przechwycony błąd zapisany na dysku. Każdy nowy błąd go nadpisuje, więc po przypadkowym
 * zamknięciu okna ten sam raport można wysłać z Ustawień (Zgłoś problem).
 */
object LastReport {
    private const val FILE = "last_report.json"

    fun save(context: Context, r: ReportRequest) {
        runCatching {
            val json = org.json.JSONObject()
                .put("kind", r.kind.name)
                .put("error", r.error ?: org.json.JSONObject.NULL)
                .put("url", r.url ?: org.json.JSONObject.NULL)
                .put("format", r.format ?: org.json.JSONObject.NULL)
                .put("log", r.log?.takeLast(60_000) ?: org.json.JSONObject.NULL)
                .put("description", r.description)
                .put("time", r.time)
            File(context.filesDir, FILE).writeText(json.toString())
        }
    }

    fun load(context: Context): ReportRequest? = runCatching {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return null
        val j = org.json.JSONObject(f.readText())
        fun str(k: String) = if (j.isNull(k)) null else j.optString(k)
        ReportRequest(
            kind = ReportRequest.Kind.valueOf(j.optString("kind", "GENERAL")),
            error = str("error"),
            url = str("url"),
            format = str("format"),
            log = str("log"),
            description = j.optString("description"),
            time = j.optLong("time"),
        )
    }.getOrNull()
}

object Reports {

    fun subject(context: Context, r: ReportRequest): String {
        val v = AppConfig.versionName(context)
        val what = when (r.kind) {
            ReportRequest.Kind.CRASH -> "Crash"
            ReportRequest.Kind.DOWNLOAD -> "Download error: " + (r.error?.lineSequence()?.firstOrNull()?.take(80) ?: "")
            ReportRequest.Kind.GENERAL -> "Problem report"
        }
        return "[SlayTube $v] $what"
    }

    /** Informacje techniczne (bez danych osobowych). */
    fun techInfo(context: Context, r: ReportRequest, includeUrl: Boolean): String = buildString {
        val s = Settings.current
        val engine = (Engine.state.value as? Engine.State.Ready)?.version ?: Engine.state.value.javaClass.simpleName
        appendLine("SlayTube ${AppConfig.versionName(context)} (${AppConfig.versionCode(context)}) • engine $engine")
        appendLine("${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) • ${Build.SUPPORTED_ABIS.firstOrNull()}")
        appendLine("lang=${s.language.ifBlank { Locale.getDefault().language }} theme=${s.theme} menu=${s.navStyle} wifiOnly=${s.wifiOnly}")
        r.format?.let { appendLine("Format: $it") }
        if (includeUrl) r.url?.let { appendLine("Link: $it") }
        r.error?.let { appendLine("Error: $it") }
    }

    fun body(context: Context, r: ReportRequest, description: String, includeTech: Boolean, includeUrl: Boolean): String = buildString {
        if (description.isNotBlank()) {
            appendLine(description.trim())
            appendLine()
        }
        if (includeTech) {
            appendLine("---- " + L.s(R.string.report_tech_header) + " ----")
            append(techInfo(context, r, includeUrl))
            r.log?.let {
                appendLine()
                appendLine("---- log ----")
                append(if (includeUrl) it else it.replace(Regex("https?://\\S+"), "<link>"))
            }
        }
    }

    /**
     * Mail z gotową treścią; długi log idzie jako załącznik.
     * Każdą aplikację pocztową adresujemy wprost (setPackage), bo systemowe okno wyboru
     * z "selektorem" mailto na wielu telefonach pokazywało pustą listę.
     */
    fun sendEmail(context: Context, subject: String, body: String): Boolean {
        val pm = context.packageManager
        val mailPackages = pm.queryIntentActivities(Intent(Intent.ACTION_SENDTO, "mailto:".toUri()), 0)
            .map { it.activityInfo.packageName }
            .distinct()
        if (mailPackages.isEmpty()) return false

        val short = body.length <= 6000
        val text = if (short) body else body.take(5500) + "\n\n" + L.s(R.string.report_log_attached)
        val file = if (short) null else attachment(context, body)

        val intents = mailPackages.map { pkg ->
            if (file == null) {
                // Bez załącznika: SENDTO mailto, które obsługuje każda aplikacja pocztowa
                Intent(Intent.ACTION_SENDTO, "mailto:".toUri()).apply {
                    setPackage(pkg)
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(AppConfig.SUPPORT_EMAIL))
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, text)
                }
            } else {
                Intent(Intent.ACTION_SEND).apply {
                    setPackage(pkg)
                    type = "message/rfc822"
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(AppConfig.SUPPORT_EMAIL))
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, text)
                    putExtra(Intent.EXTRA_STREAM, file)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }
        return runCatching {
            val start = if (intents.size == 1) {
                intents.first()
            } else {
                Intent.createChooser(intents.first(), L.s(R.string.report_send_email))
                    .putExtra(Intent.EXTRA_INITIAL_INTENTS, intents.drop(1).toTypedArray())
            }
            context.startActivity(start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
    }

    fun share(context: Context, subject: String, body: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, "$subject\n\n$body")
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, L.s(R.string.share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun copy(context: Context, subject: String, body: String) {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("SlayTube report", "$subject\n\n$body"))
    }

    private fun attachment(context: Context, body: String): Uri? = runCatching {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val f = File(dir, "slaytube-report.txt")
        f.writeText(body)
        FileProvider.getUriForFile(context, context.packageName + ".files", f)
    }.getOrNull()
}
