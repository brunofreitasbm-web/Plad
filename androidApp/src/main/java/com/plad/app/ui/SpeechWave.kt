package com.plad.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.plad.shared.model.Report
import com.plad.shared.model.Segment

/**
 * O desenho da conversa: quanto se falou em cada fatia do tempo (palavras por fatia, 0..1), tirado da transcrição.
 * Vazio quando não há trechos ou duração, e aí a onda não aparece.
 */
fun speechLevels(segments: List<Segment>, durationMs: Long, bars: Int = 64): List<Float> {
    val total = maxOf(durationMs, segments.maxOfOrNull { it.endMs } ?: 0L)
    if (segments.isEmpty() || total <= 0) return emptyList()
    val words = FloatArray(bars)
    val slot = total.toFloat() / bars
    for (s in segments) {
        val n = s.text.split(' ').count { it.isNotBlank() }.toFloat()
        val len = (s.endMs - s.startMs).coerceAtLeast(1).toFloat()
        val first = (s.startMs / slot).toInt().coerceIn(0, bars - 1)
        val last = (s.endMs / slot).toInt().coerceIn(first, bars - 1)
        for (i in first..last) {
            val overlap = minOf(s.endMs.toFloat(), (i + 1) * slot) - maxOf(s.startMs.toFloat(), i * slot)
            words[i] += n * (overlap.coerceAtLeast(0f) / len)
        }
    }
    val max = words.max()
    return if (max <= 0f) emptyList() else words.map { it / max }
}

/** Minutos citados pela análise (insights, riscos e pendências), sem repetir. */
fun keyMinutes(r: Report): List<Int> = with(r.analise) { insights + riscos + pendencias }.mapNotNull { it.minuto }.distinct().sorted()

/** Posição (0..1) de cada minuto na conversa; o que passar do fim fica de fora. */
fun pinPositions(minutes: List<Int>, durationMs: Long): List<Float> =
    if (durationMs <= 0) emptyList() else minutes.map { it * 60_000f / durationMs }.filter { it in 0f..1f }

/** Barras arredondadas com marcos por cima. Decorativa: o mesmo conteúdo está em texto. */
@Composable
fun SpeechWave(levels: List<Float>, color: Color, modifier: Modifier, pins: List<Float> = emptyList(), pinColor: Color = color) =
    Canvas(modifier.clearAndSetSemantics { }) {
        if (levels.isEmpty()) return@Canvas
        val slot = size.width / levels.size
        val w = slot * 0.6f
        levels.forEachIndexed { i, v ->
            val h = maxOf(w, size.height * (0.1f + 0.9f * v))
            drawRoundRect(color, Offset(i * slot + (slot - w) / 2, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
        }
        pins.forEach { p ->
            val x = (p * size.width).coerceIn(4.dp.toPx(), size.width - 4.dp.toPx())
            drawLine(pinColor, Offset(x, 4.dp.toPx()), Offset(x, size.height), 2.dp.toPx())
            drawCircle(pinColor, 4.dp.toPx(), Offset(x, 4.dp.toPx()))
        }
    }
