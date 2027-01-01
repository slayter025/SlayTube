package com.slaytercitytv.slaytube.data

import android.content.Context
import com.slaytercitytv.slaytube.R
import com.slaytercitytv.slaytube.transfer.Covers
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

/** Zadania pobierania: stan na żywo + historia w JSON */
object DownloadStore {
    private lateinit var file: File
    private lateinit var workRoot: File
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
        // zadania ubite razem z procesem
        _tasks.value = loaded.map {
            if (it.status.isActive) it.copy(status = TaskStatus.FAILED, message = L.s(R.string.interrupted)) else it
        }
        val thumbs = _tasks.value.map { it.thumbnail }
        io.launch { runCatching { Covers.cleanup(context, thumbs) } }
        workRoot = File(context.cacheDir, "dl")
        // foldery robocze bez zadania do ponowienia
        val keep = _tasks.value.mapNotNull { it.resumeDir }.toSet()
        io.launch { runCatching { workRoot.listFiles()?.filter { it.name !in keep }?.forEach { it.deleteRecursively() } } }
    }

    fun get(id: String): DownloadTask? = _tasks.value.firstOrNull { it.id == id }

    fun add(task: DownloadTask) {
        _tasks.update { listOf(task) + it.filterNot { t -> t.id == task.id } }
        save()
    }

    /** wiele zadań naraz, jeden zapis na dysk */
    fun addAll(list: List<DownloadTask>) {
        if (list.isEmpty()) return
        val ids = list.map { it.id }.toSet()
        _tasks.update { (list + it.filterNot { t -> t.id in ids }).sortedByDescending { t -> maxOf(t.finishedAt, t.createdAt) } }
        save()
    }

    fun update(id: String, persist: Boolean = false, block: (DownloadTask) -> DownloadTask) {
        _tasks.update { list -> list.map { if (it.id == id) block(it) else it } }
        if (persist) save()
        listener?.invoke(persist)
    }

    /** widżety podpinają się tutaj */
    @Volatile var listener: ((important: Boolean) -> Unit)? = null

    /** przy ponowieniu folder przechodzi na nowe zadanie, więc nie kasować */
    fun remove(id: String, keepWork: Boolean = false) {
        if (!keepWork) get(id)?.resumeDir?.let { dropWork(it) }
        _tasks.update { list -> list.filterNot { it.id == id } }
        save()
    }

    fun clearFinished() {
        _tasks.value.filterNot { it.status.isActive }.forEach { t -> t.resumeDir?.let { dropWork(it) } }
        _tasks.update { list -> list.filter { it.status.isActive } }
        save()
    }

    fun dropWork(dir: String) {
        if (!::workRoot.isInitialized) return
        io.launch { runCatching { File(workRoot, dir).deleteRecursively() } }
    }

    fun clearFailed() {
        _tasks.value.filter { it.status == TaskStatus.FAILED || it.status == TaskStatus.CANCELED }
            .forEach { t -> t.resumeDir?.let { dropWork(it) } }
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
