package com.plad.app.recording

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/** [merged] blocos entraram; [skipped] eram ilegíveis ou travaram no meio. Blocos vazios não contam (são o "próximo arquivo" que sobrou). */
data class MergeResult(val durationMs: Long, val merged: Int, val skipped: Int) {
    /** Só apaga os blocos se nada se perdeu: a Recording existe e, se algo entrou, o arquivo final existe e tem duração. */
    fun canDeleteBlocks(recordingExists: Boolean, outExists: Boolean) =
        recordingExists && skipped == 0 && (merged == 0 || (outExists && durationMs > 0))
}

/** Une blocos .m4a (AAC) num só arquivo sem recodificar. Blocos ilegíveis (travou no meio) são pulados. */
object SegmentMerger {
    /** Duração zero se nenhum bloco serviu (e então não cria [out]). */
    fun merge(blocks: List<File>, out: File): MergeResult {
        var merged = 0; var skipped = 0
        var muxer: MediaMuxer? = null
        var track = -1
        var offsetUs = 0L
        val buf = ByteBuffer.allocate(256 * 1024)
        val info = MediaCodec.BufferInfo()
        try {
            for (f in blocks) {
                if (f.length() == 0L) continue
                val ex = MediaExtractor()
                var last = 0L; var frameUs = 0L; var wrote = false
                try {
                    ex.setDataSource(f.path)
                    val i = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: continue
                    ex.selectTrack(i)
                    val fmt = ex.getTrackFormat(i)
                    if (muxer == null) {
                        out.parentFile?.mkdirs()
                        muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                        track = muxer.addTrack(fmt)
                        muxer.start()
                    }
                    frameUs = 1_000_000L * 1024 / fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    while (true) {
                        buf.clear()
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) break
                        last = ex.sampleTime
                        info.set(0, n, offsetUs + last, ex.sampleFlags)
                        muxer.writeSampleData(track, buf, info)
                        wrote = true
                        ex.advance()
                    }
                    offsetUs += last + frameUs
                    merged++
                } catch (_: Exception) {
                    // bloco corrompido: segue com os outros, mas o que já foi escrito ocupa tempo (senão os próximos ficam fora de ordem)
                    if (wrote) offsetUs += last + frameUs
                    skipped++
                } finally { ex.release() }
            }
        } finally {
            runCatching { muxer?.stop() }
            muxer?.release()
        }
        return MergeResult(offsetUs / 1000, merged, skipped)
    }
}
