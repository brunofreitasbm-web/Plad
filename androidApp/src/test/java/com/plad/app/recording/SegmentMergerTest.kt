package com.plad.app.recording

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * O Robolectric não tem codec nem muxer de verdade (MediaMuxer/MediaExtractor viram atrapalhos que não leem de volta o que gravam),
 * então a soma das durações de blocos reais só dá para conferir no aparelho. Aqui fica o que é lógica nossa: blocos vazios ou
 * corrompidos são pulados e, se nenhum serve, não nasce arquivo.
 */
@RunWith(RobolectricTestRunner::class)
class SegmentMergerTest {
    @Test fun skipsEmptyAndCorruptBlocks() {
        val dir = File(System.getProperty("java.io.tmpdir"), "merge-${System.nanoTime()}").apply { mkdirs() }
        val empty = File(dir, "a.m4a").apply { createNewFile() }
        val corrupt = File(dir, "b.m4a").apply { writeBytes(ByteArray(100) { 7 }) }
        val out = File(dir, "out.m4a")
        val r = SegmentMerger.merge(listOf(empty, corrupt), out)
        assertEquals(0L, r.durationMs); assertEquals(0, r.merged)   // o Robolectric pode ou não lançar no corrompido, então não fixo "skipped"
        assertFalse(out.exists())
        assertEquals(MergeResult(0L, 0, 0), SegmentMerger.merge(emptyList(), out))
    }

    @Test fun deletesBlocksOnlyWhenNothingWasLost() {
        assertTrue(MergeResult(5000, 2, 0).canDeleteBlocks(recordingExists = true, outExists = true))
        assertFalse(MergeResult(5000, 2, 1).canDeleteBlocks(true, true))   // algum bloco ficou de fora
        assertFalse(MergeResult(5000, 2, 0).canDeleteBlocks(true, outExists = false))
        assertFalse(MergeResult(0, 1, 0).canDeleteBlocks(true, true))
        assertFalse(MergeResult(5000, 2, 0).canDeleteBlocks(recordingExists = false, outExists = true))
        assertTrue(MergeResult(0, 0, 0).canDeleteBlocks(true, false))   // só blocos vazios: nada a perder
    }
}
