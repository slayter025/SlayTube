package com.slaytercitytv.slaytube.player

import kotlinx.coroutines.CoroutineScope
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Wyłącznik czasowy: zatrzymuje odtwarzanie po czasie albo na końcu utworu. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object SleepTimer {
    data class State(val endAt: Long? = null, val endOfTrack: Boolean = false) {
        val active: Boolean get() = endAt != null || endOfTrack
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun start(minutes: Int) {
        cancel()
        val end = System.currentTimeMillis() + minutes * 60_000L
        _state.value = State(endAt = end)
        job = scope.launch {
            delay(minutes.minutes)
            PlaybackService.player?.pause()
            _state.value = State()
        }
    }

    fun endOfTrack() {
        cancel()
        PlaybackService.player?.pauseAtEndOfMediaItems = true
        _state.value = State(endOfTrack = true)
    }

    fun cancel() {
        job?.cancel()
        job = null
        PlaybackService.player?.pauseAtEndOfMediaItems = false
        _state.value = State()
    }

    /** Wywoływane przez serwis, gdy odtwarzanie zatrzymało się na końcu utworu. */
    fun onPausedAtEndOfItem() {
        if (_state.value.endOfTrack) {
            PlaybackService.player?.pauseAtEndOfMediaItems = false
            _state.value = State()
        }
    }
}
