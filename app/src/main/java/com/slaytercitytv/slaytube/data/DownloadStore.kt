package com.slaytercitytv.slaytube.data

import android.content.Context
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.util.L
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File

/** Lista zadań pobierania: stan na żywo + historia zapisywana w JSON. */
object DownloadStore {
    private lateinit var file: File
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    fun init(context: Context) {
        file = File(context.filesDir, "downloads.json")
        val loaded = runCatching {
            if (!file.exists()) return@runCatching emptyList()
            val arr = JSONArray(file.readText())
            List(arr.length()) { DownloadTask.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        // Zadania przerwane przez zamknięcie procesu
        _tasks.value = loaded.map {
            if (it.status.isActive) it.copy(status = TaskStatus.FAILED, message = L.s(R.string.interrupted)) else it
        }
    }

    fun get(id: String): DownloadTask? = _tasks.value.firstOrNull { it.id == id }

    fun add(task: DownloadTask) {
        _tasks.update { listOf(task) + it.filterNot { t -> t.id == task.id } }
        save()
    }

    fun update(id: String, persist: Boolean = false, block: (DownloadTask) -> DownloadTask) {
        _tasks.update { list -> list.map { if (it.id == id) block(it) else it } }
        if (persist) save()
        listener?.invoke(persist)
    }

    /** Powiadamia widżety o zmianach (ustawiane w aplikacji). */
    @Volatile var listener: ((important: Boolean) -> Unit)? = null

    fun remove(id: String) {
        _tasks.update { list -> list.filterNot { it.id == id } }
        save()
    }

    fun clearFinished() {
        _tasks.update { list -> list.filter { it.status.isActive } }
        save()
    }

    fun clearFailed() {
        _tasks.update { list -> list.filterNot { it.status == TaskStatus.FAILED || it.status == TaskStatus.CANCELED } }
        save()
    }

    private fun save() {
        listener?.invoke(true)
        val snapshot = _tasks.value
        io.launch {
            synchronized(lock) {
                runCatching {
                    val arr = JSONArray()
                    snapshot.forEach { arr.put(it.toJson()) }
                    val tmp = File(file.parentFile, file.name + ".tmp")
                    tmp.writeText(arr.toString())
                    tmp.renameTo(file)
                }
            }
        }
    }
}
