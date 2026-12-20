package com.plad.shared

import com.plad.shared.audio.AudioLevel
import com.plad.shared.audio.levelOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioLevelTest {
    @Test fun silenceIsZero() {
        assertEquals(0f, levelOf(0, 3)); assertEquals(0f, levelOf(-5, 3))
        assertEquals(0f, levelOf(5, 1))   // ruído mínimo fica abaixo do piso
    }
    @Test fun peakIsOne() {
        assertEquals(1f, levelOf(32767, 3)); assertEquals(1f, levelOf(40000, 1))
    }
    @Test fun speechIsInTheMiddle() {
        val v = levelOf(3000, 3)   // ~ -21 dB
        assertTrue(v in 0.55f..0.75f, "valor $v")
    }
    @Test fun monotonic() {
        var last = -1f
        for (a in listOf(0, 10, 100, 1000, 5000, 20000, 32767)) { val v = levelOf(a, 3); assertTrue(v >= last); last = v }
    }
    @Test fun higherSensitivityShowsQuieterSounds() {
        assertTrue(levelOf(100, 5) > levelOf(100, 3))
        assertTrue(levelOf(100, 3) > levelOf(100, 1))
        assertEquals(0f, levelOf(100, 1))   // -50 dB, abaixo do piso de -40
    }
    @Test fun sensitivityIsClamped() {
        assertEquals(levelOf(500, 1), levelOf(500, -3)); assertEquals(levelOf(500, 5), levelOf(500, 99))
    }
    @Test fun smoothRisesFastFallsSlow() {
        val up = AudioLevel.smooth(0f, 1f); val down = AudioLevel.smooth(1f, 0f)
        assertTrue(up > 1f - down)
        assertEquals(0.6f, up, 1e-6f); assertEquals(0.85f, down, 1e-6f)
        assertEquals(0.5f, AudioLevel.smooth(0.5f, 0.5f))
    }
}
