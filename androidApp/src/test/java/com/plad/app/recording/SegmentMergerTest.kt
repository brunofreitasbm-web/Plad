package com.plad.app.recording

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse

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
        assertEquals(0L, SegmentMerger.merge(listOf(empty, corrupt), out))
        assertFalse(out.exists())
        assertEquals(0L, SegmentMerger.merge(emptyList(), out))
    }
}
