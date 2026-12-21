package com.plad.shared.audio

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.*

class SilenceTrimmerTest {
    private val rate = 16_000
    private val o = SilenceOptions(thresholdDb = 45, minMs = 2_000, padMs = 200)
    private fun tone(sec: Double) = ShortArray((sec * rate).toInt()) { (sin(2 * PI * 440 * it / rate) * 8000).toInt().toShort() }
    private fun quiet(sec: Double) = ShortArray((sec * rate).toInt())

    @Test fun findsOnlySilenceLongEnough() {
        val pcm = tone(1.0) + quiet(1.0) + tone(1.0) + quiet(5.0) + tone(1.0)
        val r = SilenceTrimmer.silentRanges(pcm, rate, o)
        assertEquals(1, r.size)
        assertEquals(3 * rate, r[0].first); assertEquals(8 * rate - 1, r[0].last)
    }

    @Test fun noiseAboveThresholdIsNotSilence() {
        val noise = ShortArray(10 * rate) { if (it % 2 == 0) 600 else -600 }      // ~ -35 dB
        assertTrue(SilenceTrimmer.silentRanges(noise, rate, o).isEmpty())
        assertEquals(1, SilenceTrimmer.silentRanges(noise, rate, o.copy(thresholdDb = 30)).size)
    }

    @Test fun cutKeepsPadAndShrinksAudio() {
        val pcm = tone(1.0) + quiet(5.0) + tone(1.0)
        val c = SilenceTrimmer.cut(pcm, rate, o)
        assertEquals(pcm.size - (5 * rate - 2 * (rate / 5)), c.pcm.size)
        assertEquals(c.removedSamples, pcm.size - c.pcm.size); assertFalse(c.allSilent)
    }

    @Test fun timesMapBackToOriginal() {
        val pcm = tone(1.0) + quiet(5.0) + tone(1.0)           // original: voz 0-1 s, silêncio 1-6 s, voz 6-7 s
        val c = SilenceTrimmer.cut(pcm, rate, o)
        assertEquals(500, c.map.originalMs(500))                // antes do corte: igual
        // cortado: voz 0-1 s, pad 1-1,2 s, pad 1,2-1,4 s (original 5,8-6 s), 2ª voz começa em 1,4 s cortado = 6 s original
        assertEquals(6_000, c.map.originalMs(1_400))
        assertEquals(6_500, c.map.originalMs(1_900))
    }

    @Test fun allSilentAndShortSilenceUntouched() {
        assertTrue(SilenceTrimmer.cut(quiet(30.0), rate, o).allSilent)
        val pcm = tone(1.0) + quiet(1.0) + tone(1.0)
        val c = SilenceTrimmer.cut(pcm, rate, o)
        assertEquals(0, c.removedSamples); assertContentEquals(pcm, c.pcm)
        assertEquals(1_700, c.map.originalMs(1_700))
    }

    @Test fun wavRoundTripAndForeignFormat() {
        val pcm = tone(0.1)
        val back = SilenceTrimmer.readWav(SilenceTrimmer.writeWav(pcm, rate))!!
        assertEquals(rate, back.second); assertContentEquals(pcm, back.first)
        assertNull(SilenceTrimmer.readWav(ByteArray(4)))
    }
}
