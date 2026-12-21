package com.plad.shared.audio

import kotlin.math.log10
import kotlin.math.sqrt

/** Quanto silêncio cortar: pausas de [minMs] ou mais, abaixo de -[thresholdDb] dB (em relação ao máximo do PCM 16 bits). */
data class SilenceOptions(val thresholdDb: Int = 45, val minMs: Long = 8_000, val padMs: Long = 400, val windowMs: Int = 50)

/** Mapa do áudio cortado para o original: cada trecho mantido sabe onde começava no original. Posições em amostras. */
class TimeMap(private val pieces: List<Piece>, val sampleRate: Int) {
    /** [outStart] = onde o trecho começa no áudio cortado; [origStart] = onde começava no original. */
    data class Piece(val outStart: Int, val origStart: Int, val length: Int)

    /** Tempo no áudio cortado -> tempo no áudio original. Passou do fim: devolve o fim do último trecho. */
    fun originalMs(trimmedMs: Long): Long {
        val t = trimmedMs * sampleRate / 1000
        if (pieces.isEmpty()) return trimmedMs
        val p = pieces.lastOrNull { it.outStart <= t } ?: pieces.first()
        val off = (t - p.outStart).coerceAtMost(p.length.toLong())
        return (p.origStart + off) * 1000 / sampleRate
    }
}

class SilenceCut(val pcm: ShortArray, val map: TimeMap, val removedSamples: Int, val allSilent: Boolean)

/** Funções puras (sem Android) do corte de silêncio longo antes da transcrição. */
object SilenceTrimmer {
    /** Faixas [início, fim) em amostras com silêncio contínuo de pelo menos [SilenceOptions.minMs]. */
    fun silentRanges(pcm: ShortArray, sampleRate: Int, o: SilenceOptions): List<IntRange> {
        val win = (sampleRate * o.windowMs / 1000).coerceAtLeast(1)
        val minSamples = sampleRate * o.minMs / 1000
        val limit = -o.thresholdDb.toDouble()
        val out = mutableListOf<IntRange>()
        var start = -1
        var i = 0
        fun close(end: Int) { if (start >= 0 && end - start >= minSamples) out += start until end; start = -1 }
        while (i < pcm.size) {
            val end = minOf(i + win, pcm.size)
            if (dbOf(pcm, i, end) <= limit) { if (start < 0) start = i } else close(i)
            i = end
        }
        close(pcm.size)
        return out
    }

    /** Remove o miolo de cada silêncio longo, mantendo [SilenceOptions.padMs] nas pontas (a pausa natural e o começo das palavras). */
    fun cut(pcm: ShortArray, sampleRate: Int, o: SilenceOptions): SilenceCut {
        val ranges = silentRanges(pcm, sampleRate, o)
        val allSilent = ranges.size == 1 && ranges[0].first == 0 && ranges[0].last + 1 == pcm.size
        val pad = (sampleRate * o.padMs / 1000).toInt()
        val kept = mutableListOf<TimeMap.Piece>()
        val out = ArrayList<Short>(pcm.size)
        var pos = 0
        fun keep(from: Int, to: Int) {
            if (to <= from) return
            kept += TimeMap.Piece(out.size, from, to - from)
            for (k in from until to) out.add(pcm[k])
        }
        for (r in ranges) {
            val s = r.first; val e = r.last + 1
            if (e - s <= 2 * pad) continue           // curto demais para sobrar algo a cortar
            keep(pos, s + pad); pos = e - pad
        }
        keep(pos, pcm.size)
        return SilenceCut(out.toShortArray(), TimeMap(kept, sampleRate), pcm.size - out.size, allSilent)
    }

    private fun dbOf(pcm: ShortArray, from: Int, to: Int): Double {
        var sum = 0.0
        for (k in from until to) sum += pcm[k].toDouble() * pcm[k]
        val rms = sqrt(sum / (to - from))
        return if (rms <= 0.0) Double.NEGATIVE_INFINITY else 20.0 * log10(rms / 32768.0)
    }

    /** Lê um WAV PCM 16 bits mono (o que o app gera). Outro formato: null (o chamador envia o áudio como está). */
    fun readWav(wav: ByteArray): Pair<ShortArray, Int>? {
        fun u16(o: Int) = (wav[o].toInt() and 0xff) or ((wav[o + 1].toInt() and 0xff) shl 8)
        fun u32(o: Int) = u16(o) or (u16(o + 2) shl 16)
        if (wav.size < 44 || String(wav, 0, 4, Charsets.ISO_8859_1) != "RIFF" || String(wav, 8, 4, Charsets.ISO_8859_1) != "WAVE") return null
        var p = 12; var rate = 0; var ok = false
        while (p + 8 <= wav.size) {
            val id = String(wav, p, 4, Charsets.ISO_8859_1); val size = u32(p + 4)
            if (id == "fmt " && p + 24 <= wav.size) { ok = u16(p + 8) == 1 && u16(p + 10) == 1 && u16(p + 22) == 16; rate = u32(p + 12) }
            if (id == "data") {
                if (!ok || rate <= 0) return null
                val n = minOf(size.coerceAtLeast(0), wav.size - (p + 8)) / 2
                return ShortArray(n) { u16(p + 8 + 2 * it).toShort() } to rate
            }
            p += 8 + size + (size and 1)
        }
        return null
    }

    fun writeWav(pcm: ShortArray, rate: Int): ByteArray {
        val data = pcm.size * 2
        val b = ByteArray(44 + data)
        fun w32(o: Int, v: Int) { for (k in 0..3) b[o + k] = (v shr (8 * k)).toByte() }
        fun w16(o: Int, v: Int) { b[o] = v.toByte(); b[o + 1] = (v shr 8).toByte() }
        "RIFF".forEachIndexed { i, c -> b[i] = c.code.toByte() }; w32(4, 36 + data)
        "WAVEfmt ".forEachIndexed { i, c -> b[8 + i] = c.code.toByte() }; w32(16, 16); w16(20, 1); w16(22, 1); w32(24, rate); w32(28, rate * 2); w16(32, 2); w16(34, 16)
        "data".forEachIndexed { i, c -> b[36 + i] = c.code.toByte() }; w32(40, data)
        pcm.forEachIndexed { i, s -> w16(44 + 2 * i, s.toInt()) }
        return b
    }
}
