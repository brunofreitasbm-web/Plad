package com.plad.app.recording

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class RecorderState(val recording: Boolean = false, val paused: Boolean = false, val elapsedMs: Long = 0, val recordingId: Long? = null, val silenced: Boolean = false)

// STUB (Task 1 substitui; assinaturas são o contrato)
object RecorderController {
    val state: StateFlow<RecorderState> = MutableStateFlow(RecorderState())
    fun start(ctx: Context, source: String = "mic") {}
    fun stop(ctx: Context) {}
    fun mark(ctx: Context) {}
    fun pause(ctx: Context) {}
}
