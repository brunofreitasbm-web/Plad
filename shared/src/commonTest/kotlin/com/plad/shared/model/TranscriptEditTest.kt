package com.plad.shared.model

import com.plad.shared.ai.FakeRecordings
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TranscriptEditTest {
    private val a = Segment(1, "Ana", 0, 1000, "oi tudo bem")
    private val b = Segment(1, "Beto", 1000, 2000, "tudo certo")

    @Test fun replacesOnlyTextKeepingSpeakerAndTimes() {
        val r = TranscriptEdit.replace(listOf(a, b), b, "  tudo ótimo  ")!!
        assertEquals(listOf(a, b.copy(text = "tudo ótimo")), r)
    }

    @Test fun blankSameOrMissingIsIgnored() {
        assertNull(TranscriptEdit.replace(listOf(a), a, "   "))
        assertNull(TranscriptEdit.replace(listOf(a), a, "oi tudo bem"))
        assertNull(TranscriptEdit.replace(listOf(a), b, "x"))
    }

    @Test fun saveRegravaSemTocarNoRelatorio() = runTest {
        val repo = FakeRecordings().apply { segs[1] = listOf(a, b) }
        assertTrue(TranscriptEdit.save(repo, 1, a, "oi, tudo ótimo"))
        assertEquals("oi, tudo ótimo", repo.segments(1)[0].text)
        assertFalse(TranscriptEdit.save(repo, 1, a, "de novo"))   // o original já mudou
        assertNull(repo.report(1))
    }
}
