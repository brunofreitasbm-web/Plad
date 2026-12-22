package com.plad.app.ui.recording

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import com.plad.app.ui.theme.LocalBrand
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
    val brand = LocalBrand.current
    var marked by remember { mutableStateOf<Long?>(null) }
    var marks by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(brand.surface).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        CompositionLocalProvider(LocalContentColor provides brand.on) {
            // os botões são medidos primeiro: em tela pequena com letra grande, quem encolhe é a onda, nunca o "Parar"
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.padding(top = 32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!state.paused) Box(Modifier.size(12.dp).background(brand.action, CircleShape))
                    Text(if (state.paused) "Em pausa" else "Gravando", style = MaterialTheme.typography.titleMedium)
                }
                Clock(clock(state.elapsedMs))
                if (!state.paused && !state.silenced) Text("Pode apagar a tela, eu continuo ouvindo", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.bodyLarge, color = brand.onSoft, textAlign = TextAlign.Center)
                Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp).clipToBounds(), contentAlignment = Alignment.Center) {
                    if (waveform) Waveform(levels, state.paused, state.silenced, Modifier.heightIn(max = 280.dp).fillMaxHeight(), marks = marks)
                }
                if (state.silenced) Row(
                    Modifier.padding(horizontal = 20.dp).fillMaxWidth().background(brand.action, MaterialTheme.shapes.large).padding(16.dp)
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Default.MicOff, null, tint = brand.onAction)
                    Text("Não estou ouvindo nada. Veja se o microfone está livre.", style = MaterialTheme.typography.bodyLarge, color = brand.onAction)
                }
                marked?.let {
                    Text(
                        "Marcado em ${clock(it)}",
                        Modifier.padding(top = 12.dp).background(brand.deep, CircleShape).padding(horizontal = 18.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
            Column(Modifier.padding(start = 20.dp, top = 24.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    { haptic.performHapticFeedback(HapticFeedbackType.LongPress); marked = state.elapsedMs; marks++; onMark() },
                    Modifier.fillMaxWidth().heightIn(min = 64.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = brand.deep, contentColor = brand.on),
                ) { Icon(Icons.Default.BookmarkBorder, null); Spacer(Modifier.width(10.dp)); Text("Marcar este momento", style = MaterialTheme.typography.titleMedium) }
                Button(
                    onStop, Modifier.fillMaxWidth().heightIn(min = 76.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = brand.action, contentColor = brand.onAction),
                ) { Icon(Icons.Default.Stop, null, Modifier.size(28.dp)); Spacer(Modifier.width(8.dp)); Text("Parar", style = MaterialTheme.typography.titleLarge) }
            }
        }
    }
}

/** O maior número que cabe na largura, até 84 sp: com uma hora ou com o texto ampliado, ele encolhe em vez de quebrar. */
@Composable
private fun Clock(text: String) = BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
    val fit = with(LocalDensity.current) { (maxWidth / (text.length * 0.56f)).toSp() }
    Text(
        text, maxLines = 1, softWrap = false,
        style = MaterialTheme.typography.displayLarge.copy(fontSize = if (fit.value < 84f) fit else 84.sp, lineHeight = 1.1.em, letterSpacing = (-0.03).em, fontFeatureSettings = "tnum"),
    )
}
