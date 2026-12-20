package com.plad.app.recording

import com.plad.app.recording.RecordingLimits.Level
import com.plad.shared.settings.RecordingSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecordingLimitsTest {
    private val limit = 4 * 3_600_000L

    @Test fun levelsFollowLimitAndWarning() {
        assertEquals(Level.OK, RecordingLimits.level(limit * 79 / 100, limit, 80))
        assertEquals(Level.WARN, RecordingLimits.level(limit * 80 / 100, limit, 80))
        assertEquals(Level.STOP, RecordingLimits.level(limit, limit, 80))
    }

    @Test fun spaceCheck() {
        assertTrue(RecordingLimits.hasSpace(300L * 1024 * 1024, 300))
        assertFalse(RecordingLimits.hasSpace(300L * 1024 * 1024 - 1, 300))
    }

    @Test fun formatsElapsed() {
        assertEquals("1:12:05", RecordingLimits.format(4_325_000))
        assertEquals("3:07", RecordingLimits.format(187_000))
    }

    @Test fun defaultsMatchSpec() {
        assertEquals(listOf(32, 10, 4, 80, 300), listOf(RecordingSettings.kbps, RecordingSettings.blockMinutes, RecordingSettings.maxHours, RecordingSettings.warnPercent, RecordingSettings.minFreeMb).map { it.default })
    }

    @Test fun resumesOnlyWhenSystemRestartedRecently() {
        val now = 1_000_000L
        val recent = now - 60_000
        assertTrue(RecordingLimits.shouldResume(true, 7, recent, now))
        assertFalse(RecordingLimits.shouldResume(false, 7, recent, now))   // toque do usuário
        assertFalse(RecordingLimits.shouldResume(true, 7, now - RecordingLimits.RESUME_WINDOW_MS - 1, now))   // prefs velhas
        assertFalse(RecordingLimits.shouldResume(true, 0, recent, now))   // nada a retomar
    }
}
