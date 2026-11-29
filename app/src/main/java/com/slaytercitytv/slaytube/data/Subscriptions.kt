package com.slaytercitytv.slaytube.data

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.SlayTubeApp
import com.slaytercitytv.slaytube.download.DownloadScheduler
import com.slaytercitytv.slaytube.engine.YtDlp
import com.slaytercitytv.slaytube.ui.MainActivity
import com.slaytercitytv.slaytube.util.L
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Obserwowany kanał. autoMode: "none", "audio" albo "video". */
data class Subscription(
    val url: String,
    val name: String,
    val avatar: String?,
    val autoMode: String,
    val addedAt: Long,
    val known: Set<String>,
    val lastChecked: Long = 0,
)

/** Film w zakładce "Nowe". */
data class FeedItem(
    val id: String,
    val url: String,
    val title: String,
    val channel: String,
    val channelUrl: String,
    val thumbnail: String?,
    val duration: Long?,
    val foundAt: Long,
    val isNew: Boolean,
)

object SubscriptionStore {
    private const val MAX_FEED = 200
    private lateinit var dir: File
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val _subs = MutableStateFlow<List<Subscription>>(emptyList())
    val subscriptions: StateFlow<List<Subscription>> = _subs.asStateFlow()
    private val _feed = MutableStateFlow<List<FeedItem>>(emptyList())
    val feed: StateFlow<List<FeedItem>> = _feed.asStateFlow()

    @Volatile var listener: (() -> Unit)? = null

    fun init(context: Context) {
        dir = context.filesDir
        _subs.value = runCatching {
            val f = File(dir, "subscriptions.json")
            if (!f.exists()) return@runCatching emptyList()
            val arr = JSONArray(f.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val k = o.optJSONArray("known") ?: JSONArray()
                Subscription(
                    url = o.optString("url"),
                    name = o.optString("name"),
                    avatar = o.optString("avatar").ifBlank { null },
                    autoMode = o.optString("auto", "none"),
                    addedAt = o.optLong("addedAt"),
                    known = List(k.length()) { k.getString(it) }.toSet(),
                    lastChecked = o.optLong("lastChecked"),
                )
            }
        }.getOrDefault(emptyList())
        _feed.value = runCatching {
            val f = File(dir, "feed.json")
            if (!f.exists()) return@runCatching emptyList()
            val arr = JSONArray(f.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                FeedItem(
                    id = o.optString("id"),
                    url = o.optString("url"),
                    title = o.optString("title"),
                    channel = o.optString("channel"),
                    channelUrl = o.optString("channelUrl"),
                    thumbnail = o.optString("thumbnail").ifBlank { null },
                    duration = o.optLong("duration", -1).takeIf { it > 0 },
                    foundAt = o.optLong("foundAt"),
                    isNew = o.optBoolean("isNew"),
                )
            }
        }.getOrDefault(emptyList())
    }

    val newCount: Int get() = _feed.value.count { it.isNew }

    fun isSubscribed(url: String?): Boolean {
        url ?: return false
        val u = url.trimEnd('/')
        return _subs.value.any { it.url.trimEnd('/') == u }
    }

    /** Dodaje kanał: pobiera jego najnowsze filmy i pokazuje kilka w zakładce "Nowe". */
    suspend fun subscribe(url: String): Subscription = mutex.withLock {
        val feed = YtDlp.channelFeed(url)
        _subs.value.firstOrNull { it.url == feed.url }?.let { return@withLock it }
        val sub = Subscription(
            url = feed.url, name = feed.name, avatar = feed.avatar, autoMode = "none",
            addedAt = System.currentTimeMillis(), known = feed.items.map { it.id }.toSet(),
            lastChecked = System.currentTimeMillis(),
        )
        _subs.update { it + sub }
        val now = System.currentTimeMillis()
        addToFeed(feed.items.take(5).mapIndexed { i, it -> it.toFeed(sub, now - i, isNew = false) })
        save()
        sub
    }

    fun unsubscribe(url: String) {
        _subs.update { list -> list.filterNot { it.url == url } }
        _feed.update { list -> list.filterNot { it.channelUrl == url } }
        save()
    }

    fun setAutoMode(url: String, mode: String) {
        _subs.update { list -> list.map { if (it.url == url) it.copy(autoMode = mode) else it } }
        save()
    }

    fun markAllSeen() {
        if (_feed.value.none { it.isNew }) return
        _feed.update { list -> list.map { it.copy(isNew = false) } }
        save()
    }

    fun removeFromFeed(id: String) {
        _feed.update { list -> list.filterNot { it.id == id } }
        save()
    }

    private fun SearchItem.toFeed(sub: Subscription, time: Long, isNew: Boolean) = FeedItem(
        id = id, url = url, title = title, channel = sub.name, channelUrl = sub.url,
        thumbnail = thumbnail, duration = duration, foundAt = time, isNew = isNew,
    )

    private fun addToFeed(items: List<FeedItem>) {
        _feed.update { old ->
            (items + old.filterNot { o -> items.any { it.id == o.id } })
                .sortedByDescending { it.foundAt }
                .take(MAX_FEED)
        }
    }

    /** Sprawdza wszystkie kanały. Zwraca nowe filmy. */
    suspend fun checkAll(context: Context): List<FeedItem> = mutex.withLock {
        val found = mutableListOf<FeedItem>()
        for (sub in _subs.value) {
            val feed = runCatching { YtDlp.channelFeed(sub.url) }.getOrNull() ?: continue
            val fresh = feed.items.filter { it.id !in sub.known }
            val now = System.currentTimeMillis()
            val items = fresh.mapIndexed { i, it -> it.toFeed(sub, now - i, isNew = true) }
            found += items
            _subs.update { list ->
                list.map {
                    if (it.url == sub.url) it.copy(
                        known = (it.known + feed.items.map { f -> f.id }).toList().takeLast(300).toSet(),
                        lastChecked = now,
                        avatar = feed.avatar ?: it.avatar,
                        name = feed.name,
                    ) else it
                }
            }
            if (sub.autoMode != "none") items.forEach { autoDownload(context, it, sub.autoMode) }
        }
        if (found.isNotEmpty()) addToFeed(found)
        save()
        found
    }

    private fun autoDownload(context: Context, item: FeedItem, mode: String) {
        val s = Settings.current
        val spec = if (mode == "audio") DownloadSpec(
            kind = DownloadKind.AUDIO, audioFormat = s.audioFormat, audioQuality = s.audioQuality
        ) else DownloadSpec(kind = DownloadKind.VIDEO, height = s.defaultHeight, container = s.container)
        val task = DownloadTask(
            id = UUID.randomUUID().toString(),
            url = item.url,
            title = item.title,
            thumbnail = item.thumbnail,
            uploader = item.channel,
            duration = item.duration,
            spec = spec,
            artist = item.channel,
            channelUrl = item.channelUrl,
        )
        // Z tła pobieranie idzie przez zadania zaplanowane (warunki z ustawień: Wi-Fi, ładowanie, noc)
        DownloadScheduler.schedule(context, task)
    }

    private fun save() {
        val subs = _subs.value
        val feed = _feed.value
        listener?.invoke()
        io.launch {
            runCatching {
                val a = JSONArray()
                subs.forEach {
                    a.put(
                        JSONObject().put("url", it.url).put("name", it.name).put("avatar", it.avatar ?: "")
                            .put("auto", it.autoMode).put("addedAt", it.addedAt).put("lastChecked", it.lastChecked)
                            .put("known", JSONArray(it.known.toList()))
                    )
                }
                File(dir, "subscriptions.json").writeText(a.toString())
                val b = JSONArray()
                feed.forEach {
                    b.put(
                        JSONObject().put("id", it.id).put("url", it.url).put("title", it.title)
                            .put("channel", it.channel).put("channelUrl", it.channelUrl)
                            .put("thumbnail", it.thumbnail ?: "").put("duration", it.duration ?: -1)
                            .put("foundAt", it.foundAt).put("isNew", it.isNew)
                    )
                }
                File(dir, "feed.json").writeText(b.toString())
            }
        }
    }

    // ---------------- Praca w tle ----------------

    private const val WORK = "subscriptions_check"

    fun schedule(context: Context, replace: Boolean = false) {
        val wm = WorkManager.getInstance(context)
        if (_subs.value.isEmpty()) {
            wm.cancelUniqueWork(WORK)
            return
        }
        val hours = Settings.current.subsIntervalHours.coerceIn(1, 24).toLong()
        val req = PeriodicWorkRequestBuilder<SubscriptionWorker>(hours, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(hours, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(
            WORK,
            if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            req
        )
    }

    fun notifyNew(context: Context, items: List<FeedItem>) {
        if (items.isEmpty() || !Settings.current.subsNotify) return
        val nm = context.getSystemService(NotificationManager::class.java)
        val open = PendingIntent.getActivity(
            context, 5,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_NEW)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val style = NotificationCompat.InboxStyle()
        items.take(5).forEach { style.addLine("${it.channel}: ${it.title}") }
        val n = NotificationCompat.Builder(context, SlayTubeApp.CHANNEL_SUBS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setColor(0xFFFF2E63.toInt())
            .setContentTitle(L.s(R.string.notif_new_videos, items.size))
            .setContentText(items.first().let { "${it.channel}: ${it.title}" })
            .setStyle(style)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { nm.notify(777, n) }
    }
}

class SubscriptionWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val found = runCatching { SubscriptionStore.checkAll(applicationContext) }.getOrElse { return Result.retry() }
        SubscriptionStore.notifyNew(applicationContext, found)
        return Result.success()
    }
}
