package com.plad.app.ui.recording

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.plad.app.recording.RecorderController
import com.plad.app.recording.RecorderState
import kotlinx.coroutines.flow.StateFlow
import com.plad.app.ui.clock

/** Quase vazia: cronômetro, Marcar e Parar. A tela pode apagar; a gravação segue no serviço. */
@Composable
fun RecordingScreen(
    state: RecorderState, onMark: () -> Unit, onStop: () -> Unit,
    waveform: Boolean = true,
    levels: StateFlow<Float> = RecorderController.level,
    onWatching: (Boolean) -> Unit = RecorderController::setWatchingLevel,
) {
    // O serviço só lê o microfone para as ondas enquanto a tela está visível (tela apagada / outro app = desligado).
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, waveform) {
        if (!waveform) { onWatching(false); return@DisposableEffect onDispose { } }
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_START) onWatching(true) else if (e == Lifecycle.Event.ON_STOP) onWatching(false)
        }
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) onWatching(true)
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); onWatching(false) }
    }
    val haptic = LocalHapticFeedback.current
    var marked by remember { mutableStateOf<Long?>(null) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Text(if (state.paused) "Em pausa" else "Gravando", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            clock(state.elapsedMs), Modifier.padding(vertical = 8.dp),
            fontSize = 64.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center,
        )
        if (waveform) Waveform(levels, state.paused, state.silenced, Modifier.padding(vertical = 16.dp))
        if (state.silenced) Card(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.MicOff, null)
                Text("Não estou ouvindo nada. Veja se o microfone está livre.", style = MaterialTheme.typography.bodyLarge)
            }
        }
        marked?.let { Text("Marcado em ${clock(it)}", Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.weight(1f))
        OutlinedButton(
            { haptic.performHapticFeedback(HapticFeedbackType.LongPress); marked = state.elapsedMs; onMark() },
            Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) { Icon(Icons.Default.BookmarkAdd, null); Spacer(Modifier.width(8.dp)); Text("Marcar este momento") }
        Spacer(Modifier.height(12.dp))
        Button(
            onStop, Modifier.fillMaxWidth().heightIn(min = 64.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface, contentColor = MaterialTheme.colorScheme.surface),
        ) { Icon(Icons.Default.Stop, null); Spacer(Modifier.width(8.dp)); Text("Parar", style = MaterialTheme.typography.titleMedium) }
    }
}
