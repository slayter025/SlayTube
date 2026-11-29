package com.slaytercitytv.slaytube.data

import android.content.Context
import androidx.core.content.edit
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Okienko z prośbą o wsparcie: pojawia się co [EVERY] udanych pobrań,
 * ale najwyżej [MAX_PER_WEEK] razy w ciągu 7 dni.
 */
object SupportPrompt {
    const val EVERY = 10
    const val MAX_PER_WEEK = 3
    private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

    private lateinit var prefs: SharedPreferences
    private val _pending = MutableStateFlow(false)
    val pending: StateFlow<Boolean> = _pending.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("support_prompt", Context.MODE_PRIVATE)
        _pending.value = prefs.getBoolean("pending", false)
    }

    private fun shownTimes(): List<Long> =
        prefs.getString("shown", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }

    @Synchronized
    fun onDownloadCompleted() {
        if (!::prefs.isInitialized) return
        val count = prefs.getInt("count", 0) + 1
        val sinceLast = prefs.getInt("sinceLast", 0) + 1
        prefs.edit {
            putInt("count", count)
            putInt("sinceLast", sinceLast)
        }
        if (sinceLast < EVERY || _pending.value) return
        val now = System.currentTimeMillis()
        val recent = shownTimes().filter { now - it < WEEK_MS }
        if (recent.size >= MAX_PER_WEEK) return
        prefs.edit {
            putInt("sinceLast", 0)
            putString("shown", (recent + now).joinToString(","))
            putBoolean("pending", true)
        }
        _pending.value = true
    }

    /** Łączna liczba udanych pobrań (do pokazania w okienku). */
    val totalDownloads: Int get() = if (::prefs.isInitialized) prefs.getInt("count", 0) else 0

    fun dismiss() {
        _pending.value = false
        prefs.edit { putBoolean("pending", false) }
    }

    /** Do testów: wymusza pokazanie okienka. */
    fun forceShow() {
        _pending.value = true
    }
}
