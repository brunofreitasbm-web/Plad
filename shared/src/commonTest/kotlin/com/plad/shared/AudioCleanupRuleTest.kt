package com.plad.shared

import com.plad.shared.model.Recording
import com.plad.shared.model.Status
import com.plad.shared.settings.PrivacySettings.audioExpired
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AudioCleanupRuleTest {
    private val h = 3_600_000L
    private fun rec(status: Status = Status.READY, keep: Boolean = false) = Recording(startedAt = 0, status = status, readyAt = 1000, keepAudio = keep)

    @Test fun neverDeletesUnlessReady() {
        Status.entries.filter { it != Status.READY }.forEach { assertFalse(audioExpired(rec(it), "now", 1000 + 999 * h)) }
    }
    @Test fun neverDeletesKeepAudio() = assertFalse(audioExpired(rec(keep = true), "now", 1000 + 999 * h))
    @Test fun neverPolicyKeeps() = assertFalse(audioExpired(rec(), "never", 1000 + 999 * h))
    @Test fun immediateDeletesAtOnce() = assertTrue(audioExpired(rec(), "now", 1000))
    @Test fun respectsDeadline() {
        assertFalse(audioExpired(rec(), "48h", 1000 + 47 * h))
        assertTrue(audioExpired(rec(), "48h", 1000 + 48 * h))
    }
    @Test fun alreadyDeletedIsSkipped() = assertFalse(audioExpired(rec().copy(audioDeletedAt = 5), "now", 99 * h))

    private fun drop(r: Recording, keep: Boolean = false, drive: Boolean = true, sends: Boolean = true) =
        com.plad.shared.settings.PrivacySettings.transcriptDroppable(r, keep, drive, sends)

    @Test fun transcriptWaitsForDriveWhenItWillBeSent() {
        assertFalse(drop(rec()))                                   // READY, Drive ligado, ainda sem driveDocId
        assertTrue(drop(rec().copy(driveDocId = "d")))
        assertTrue(drop(rec(), drive = false)); assertTrue(drop(rec(), sends = false))
        assertFalse(drop(rec().copy(driveDocId = "d"), keep = true)); assertFalse(drop(rec(Status.ANALYZING), drive = false))
    }
}
