package com.slaytercitytv.slaytube.download

import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.io.File

/** wolne miejsce: pobieranie idzie do cache, gotowy plik do pamięci telefonu */
object Storage {
    /** zapas na start; łączenie potrzebuje drugie tyle, co części */
    const val MIN_FREE = 500L * 1024 * 1024

    class NoSpace(val needed: Long) : Exception("no space")

    fun free(context: Context): Long {
        fun of(path: String) = runCatching { StatFs(path).availableBytes }.getOrDefault(Long.MAX_VALUE)
        return minOf(of(context.cacheDir.path), of(Environment.getExternalStorageDirectory().path))
    }

    fun partsSize(dir: File): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    /** brak miejsca w komunikacie albo za mało wolnego na złączenie tego, co już jest */
    fun looksLikeNoSpace(e: Throwable, free: Long, parts: Long): Boolean {
        val m = (e.message ?: e.toString())
        if (m.contains("No space left", true) || m.contains("Errno 28") || m.contains("ENOSPC")) return true
        // łączenie nie zostawiło pliku wynikowego, a miejsca jest mniej niż części
        val mergeFailed = m.contains(".temp.") && m.contains("Errno 2")
        return mergeFailed && free < parts
    }
}
