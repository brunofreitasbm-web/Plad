package com.plad.app.recording

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/** Une blocos .m4a (AAC) num só arquivo sem recodificar. Blocos ilegíveis (travou no meio) são pulados. */
object SegmentMerger {
    /** Devolve a duração do arquivo final em ms, ou 0 se nenhum bloco serviu (e então não cria [out]). */
    fun merge(blocks: List<File>, out: File): Long {
        var muxer: MediaMuxer? = null
        var track = -1
        var offsetUs = 0L
        val buf = ByteBuffer.allocate(256 * 1024)
        val info = MediaCodec.BufferInfo()
        try {
            for (f in blocks) {
                if (f.length() == 0L) continue
                val ex = MediaExtractor()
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
                    val frameUs = 1_000_000L * 1024 / fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    var last = 0L
                    while (true) {
                        buf.clear()
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) break
                        last = ex.sampleTime
                        info.set(0, n, offsetUs + last, ex.sampleFlags)
                        muxer.writeSampleData(track, buf, info)
                        ex.advance()
                    }
                    offsetUs += last + frameUs
                } catch (_: Exception) {
                    // bloco corrompido: segue com os outros
                } finally { ex.release() }
            }
        } finally {
            runCatching { muxer?.stop() }
            muxer?.release()
        }
        return offsetUs / 1000
    }
}
