package com.plad.app.ui.recording

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.plad.app.ui.theme.LocalBrand
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

/** Buffer circular dos últimos níveis (0..1). [ordered] devolve do mais antigo ao mais novo. */
class LevelBuffer(val size: Int = WaveformDefaults.BARS) {
    private val data = FloatArray(size)
    private var head = 0
    fun push(v: Float) { data[head] = v.coerceIn(0f, 1f); head = (head + 1) % size }
    fun clear() { data.fill(0f); head = 0 }
    fun ordered(): FloatArray = FloatArray(size) { data[(head + it) % size] }
}

object WaveformDefaults {
    const val BARS = 40
    const val STEP_MS = 100L
}

/** O usuário desligou as animações no Android ("Remover animações"): escala de duração = 0. */
@Composable
fun animationsRemoved(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/**
 * Ondas rolando da direita para a esquerda. Decorativa (sem semântica). Silêncio = linha baixa; pausa = apagada; silenciado = cor de erro.
 * Cada aumento de [marks] solta um marco que rola junto com as barras.
 * Sem animações, mostra só um medidor estático do nível atual (sem rolagem).
 */
@Composable
fun Waveform(
    level: StateFlow<Float>, paused: Boolean, silenced: Boolean, modifier: Modifier = Modifier, reduceMotion: Boolean = animationsRemoved(),
    color: Color = LocalBrand.current.on, alert: Color = LocalBrand.current.action, marks: Int = 0,
) {
    val buffer = remember { LevelBuffer() }
    val pins = remember { LevelBuffer() }
    val total by rememberUpdatedState(marks)
    var pinned by remember { mutableIntStateOf(marks) }
    var frame by remember { mutableIntStateOf(0) }   // lido só ao desenhar: não recompõe a tela inteira
    var current by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(paused, silenced, reduceMotion) {
        if (paused || silenced) { buffer.clear(); pins.clear(); pinned = total; current = 0f; frame++; return@LaunchedEffect }
        while (true) {
            val v = level.value
            if (reduceMotion) current = v else { buffer.push(v); pins.push(if (total > pinned) 1f else 0f); pinned = total }
            frame++
            delay(if (reduceMotion) 250L else WaveformDefaults.STEP_MS)
        }
    }
    val base = if (silenced) alert else color
    val ink = if (paused) base.copy(alpha = 0.25f) else base
    Canvas(modifier.fillMaxWidth().heightIn(min = 56.dp).clearAndSetSemantics { }) {
        frame.let { }   // assina o redesenho
        if (reduceMotion) drawMeter(current, ink) else { drawBars(buffer.ordered(), ink); drawPins(pins.ordered(), alert) }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBars(levels: FloatArray, color: Color) {
    val n = levels.size
    val slot = size.width / n
    val barW = slot * 0.6f
    val minH = 4.dp.toPx()
    for (i in 0 until n) {
        val h = minH + (size.height - minH) * levels[i]
        drawRoundRect(color, Offset(i * slot + (slot - barW) / 2, (size.height - h) / 2), Size(barW, h), CornerRadius(barW / 2))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPins(pins: FloatArray, color: Color) {
    val slot = size.width / pins.size
    val r = 5.dp.toPx()
    pins.forEachIndexed { i, p ->
        if (p == 0f) return@forEachIndexed
        val x = i * slot + slot / 2
        drawLine(color, Offset(x, r), Offset(x, size.height), 2.dp.toPx())
        drawCircle(color, r, Offset(x, r))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMeter(level: Float, color: Color) {
    val h = 8.dp.toPx()
    val y = (size.height - h) / 2
    drawRoundRect(color.copy(alpha = 0.2f), Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
    drawRoundRect(color, Offset(0f, y), Size(maxOf(h, size.width * level), h), CornerRadius(h / 2))
}
