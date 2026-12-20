package com.plad.app.recording

import android.content.Context
import android.content.Intent
import android.os.StatFs
import android.widget.Toast
import com.plad.app.AppGraph
import com.plad.app.calls.CallNotifications
import com.plad.shared.settings.RecordingSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class RecorderState(val recording: Boolean = false, val paused: Boolean = false, val elapsedMs: Long = 0, val recordingId: Long? = null, val silenced: Boolean = false)

object RecorderController {
    internal val mutableState = MutableStateFlow(RecorderState())
    val state: StateFlow<RecorderState> = mutableState

    /** Nível do microfone 0..1, SEPARADO do [state] (muda 10x/s; não deve recompor quem só quer o cronômetro). */
    internal val mutableLevel = MutableStateFlow(0f)
    val level: StateFlow<Float> = mutableLevel

    /** Ligado pela tela de gravação enquanto visível; o serviço só lê o microfone para as ondas com isto ligado. */
    internal val mutableWatching = MutableStateFlow(false)
    val watchingLevel: StateFlow<Boolean> = mutableWatching
    fun setWatchingLevel(on: Boolean) { mutableWatching.value = on }

    /** Origem da gravação em andamento (mic, meet, whatsapp...); o modo chamadas só para o que ele mesmo começou. */
    @Volatile var activeSource = "mic"; internal set

    /** Precisa ser chamado com o app visível (atividade) ou por um serviço de acessibilidade. */
    fun start(ctx: Context, source: String = "mic") {
        val minMb = AppGraph.settings.get(RecordingSettings.minFreeMb)
        if (!RecordingLimits.hasSpace(StatFs(ctx.filesDir.path).availableBytes, minMb)) {
            Toast.makeText(ctx, "Pouco espaço livre no celular (mínimo $minMb MB). Libere espaço e tente de novo.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            ctx.startForegroundService(Intent(ctx, RecordingService::class.java).putExtra(RecordingService.EXTRA_SOURCE, source))
        } catch (e: Exception) {   // Android 12+ recusa em segundo plano (ForegroundServiceStartNotAllowedException); não pode derrubar quem chamou
            if (source != "mic") CallNotifications.ask(ctx, source)
        }
    }

    fun stop(ctx: Context) = send(ctx, RecordingService.ACTION_STOP)
    fun mark(ctx: Context) = send(ctx, RecordingService.ACTION_MARK)
    fun pause(ctx: Context) = send(ctx, RecordingService.ACTION_PAUSE)

    private fun send(ctx: Context, action: String) {
        if (!mutableState.value.recording) return
        ctx.startService(Intent(ctx, RecordingService::class.java).setAction(action))
    }
}
