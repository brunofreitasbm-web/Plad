package com.plad.shared.audio

import kotlin.math.log10

/** Funções puras do medidor de nível da gravação (ondas). Sem Android: testáveis na JVM. */
object AudioLevel {
    const val MAX_AMPLITUDE = 32767.0
    const val SENSITIVITY_MIN = 1
    const val SENSITIVITY_MAX = 5

    /** Piso em dB: abaixo dele é silêncio. Quanto maior a sensibilidade, mais baixo o piso (capta sons mais fracos). 1 → -40, 3 → -60, 5 -> -80. */
    fun floorDb(sensitivity: Int): Double = -30.0 - 10.0 * sensitivity.coerceIn(SENSITIVITY_MIN, SENSITIVITY_MAX)

    /** [amplitude] vem de MediaRecorder.getMaxAmplitude() (0..32767). Devolve 0..1 em escala dB, com o piso da [sensitivity] (1–5). */
    fun levelOf(amplitude: Int, sensitivity: Int): Float {
        if (amplitude <= 0) return 0f
        val db = 20.0 * log10(amplitude.coerceAtMost(MAX_AMPLITUDE.toInt()) / MAX_AMPLITUDE)
        val floor = floorDb(sensitivity)
        return ((db - floor) / -floor).coerceIn(0.0, 1.0).toFloat()
    }

    /** Sobe rápido, desce devagar (evita barras tremendo). */
    fun smooth(previous: Float, next: Float, attack: Float = 0.6f, release: Float = 0.15f): Float {
        val k = if (next > previous) attack else release
        return (previous + (next - previous) * k).coerceIn(0f, 1f)
    }
}

fun levelOf(amplitude: Int, sensitivity: Int): Float = AudioLevel.levelOf(amplitude, sensitivity)
