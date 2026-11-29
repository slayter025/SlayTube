package com.slaytercitytv.slaytube.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.data.DownloadSpec
import com.slaytercitytv.slaytube.data.DownloadStore
import com.slaytercitytv.slaytube.data.DownloadTask
import com.slaytercitytv.slaytube.data.MediaInfo
import com.slaytercitytv.slaytube.data.SearchItem
import com.slaytercitytv.slaytube.data.Settings
import com.slaytercitytv.slaytube.data.SubscriptionStore
import com.slaytercitytv.slaytube.data.TaskStatus
import com.slaytercitytv.slaytube.download.DownloadScheduler
import com.slaytercitytv.slaytube.download.DownloadService
import com.slaytercitytv.slaytube.engine.Engine
import com.slaytercitytv.slaytube.engine.YtDlp
import com.slaytercitytv.slaytube.ui.player.PlayerActivity
import com.slaytercitytv.slaytube.util.L
import com.slaytercitytv.slaytube.util.Links
import com.slaytercitytv.slaytube.util.cleanError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class SheetState(
    val url: String,
    val preview: SearchItem? = null,
    val info: MediaInfo? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val streaming: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    // Nawigacja
    var tab by mutableIntStateOf(0)
    var libraryTab by mutableIntStateOf(0)
    /** Otwarte okno zgłoszenia problemu. */
    var report by mutableStateOf<com.slaytercitytv.slaytube.util.ReportRequest?>(null)
    /** Otwiera menu boczne (ustawiane przez AppRoot, gdy wybrano menu boczne). */
    var openDrawer by mutableStateOf<(() -> Unit)?>(null)
    var feedRefreshing by mutableStateOf(false)
        private set
    var subscribing by mutableStateOf(false)
        private set
    var browserRequest by mutableStateOf<String?>(null)

    // Wyszukiwanie
    var query by mutableStateOf("")
    var results by mutableStateOf<List<SearchItem>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    var searchError by mutableStateOf<String?>(null)
        private set
    var lastQuery by mutableStateOf<String?>(null)
        private set
    private var searchJob: Job? = null

    // Arkusz pobierania
    var sheet by mutableStateOf<SheetState?>(null)
        private set
    private var infoJob: Job? = null

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events

    fun toast(msg: String) {
        _events.tryEmit(msg)
    }

    fun search(q: String = query) {
        val text = q.trim()
        if (text.isEmpty()) return
        if (Links.looksLikeUrl(text)) {
            openSheet(text)
            return
        }
        query = text
        Settings.addHistory(text)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            searching = true
            searchError = null
            lastQuery = text
            try {
                results = YtDlp.search(text)
                if (results.isEmpty()) searchError = L.s(R.string.no_results, text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                searchError = cleanError(e)
            } finally {
                searching = false
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        query = ""
        results = emptyList()
        searchError = null
        searching = false
        lastQuery = null
    }

    fun openSheet(rawUrl: String, preview: SearchItem? = null) {
        val url = Links.normalize(rawUrl)
        sheet = SheetState(url = url, preview = preview)
        loadInfo()
    }

    fun loadInfo() {
        val s = sheet ?: return
        infoJob?.cancel()
        sheet = s.copy(loading = true, error = null)
        infoJob = viewModelScope.launch {
            try {
                val info = YtDlp.fetchInfo(s.url)
                if (sheet?.url == s.url) sheet = sheet?.copy(info = info, loading = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (sheet?.url == s.url) sheet = sheet?.copy(loading = false, error = cleanError(e))
            }
        }
    }

    fun closeSheet() {
        infoJob?.cancel()
        sheet = null
    }

    fun download(spec: DownloadSpec, scheduled: Boolean = false) {
        val s = sheet ?: return
        val info = s.info
        val task = DownloadTask(
            id = UUID.randomUUID().toString(),
            url = s.url,
            title = info?.title ?: s.preview?.title ?: s.url,
            thumbnail = info?.thumbnail ?: s.preview?.thumbnail,
            uploader = info?.uploader ?: s.preview?.channel,
            duration = info?.duration ?: s.preview?.duration,
            spec = spec,
            artist = info?.artist,
            album = info?.album,
            channelUrl = info?.channelUrl,
        )
        closeSheet()
        if (scheduled) {
            DownloadScheduler.schedule(getApplication(), task)
            toast(L.s(R.string.scheduled_toast, spec.label()))
        } else {
            DownloadService.enqueue(getApplication(), task)
            toast(L.s(R.string.added_to_queue, spec.label()))
        }
    }

    fun retry(task: DownloadTask) {
        DownloadStore.remove(task.id)
        DownloadService.enqueue(
            getApplication(),
            task.copy(
                id = UUID.randomUUID().toString(),
                status = TaskStatus.QUEUED,
                progress = 0f,
                message = null,
                speed = null,
                eta = -1,
                outputs = emptyList(),
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    /** Odtwarzanie online bez pobierania. */
    fun stream() {
        val s = sheet ?: return
        if (s.streaming) return
        sheet = s.copy(streaming = true)
        viewModelScope.launch {
            try {
                val st = YtDlp.streamInfo(s.url)
                PlayerActivity.startStream(
                    getApplication(),
                    video = st.video,
                    audio = st.audio,
                    userAgent = st.userAgent,
                    title = s.info?.title ?: s.preview?.title ?: "",
                    artist = s.info?.uploader ?: s.preview?.channel,
                    artwork = s.info?.thumbnail ?: s.preview?.thumbnail,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(cleanError(e))
            } finally {
                sheet = sheet?.copy(streaming = false)
            }
        }
    }

    /** Dodaje kanał do obserwowanych (adres kanału lub dowolnego filmu z niego). */
    fun subscribe(url: String, onDone: (() -> Unit)? = null) {
        if (subscribing) return
        subscribing = true
        viewModelScope.launch {
            try {
                val t = url.trim()
                val target = if (t.startsWith("@")) "https://www.youtube.com/$t" else Links.normalize(t)
                val sub = SubscriptionStore.subscribe(target)
                SubscriptionStore.schedule(getApplication())
                toast(L.s(R.string.subscribed_toast, sub.name))
                onDone?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(cleanError(e))
            } finally {
                subscribing = false
            }
        }
    }

    fun refreshFeed() {
        if (feedRefreshing) return
        feedRefreshing = true
        viewModelScope.launch {
            try {
                val found = SubscriptionStore.checkAll(getApplication())
                toast(if (found.isEmpty()) L.s(R.string.feed_nothing_new) else L.q(R.plurals.new_videos, found.size))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(cleanError(e))
            } finally {
                feedRefreshing = false
            }
        }
    }

    fun updateEngine() {
        viewModelScope.launch {
            try {
                toast(Engine.update())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(e.message ?: L.s(R.string.engine_update_failed_generic))
            }
        }
    }
}
