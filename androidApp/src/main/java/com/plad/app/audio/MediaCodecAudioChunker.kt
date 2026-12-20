package com.plad.app.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.plad.shared.net.AudioChunker
import com.plad.shared.net.TranscriptionException
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decodifica só o trecho pedido (seek + decodificação), então um áudio de 1h30 nunca fica inteiro na memória:
 * cada pedaço de 100 s vira ~3,2 MB de WAV PCM 16 kHz mono 16 bits. Não há arquivo temporário: o pedaço vai direto ao envio.
 */
class MediaCodecAudioChunker : AudioChunker {
    override fun durationMs(path: String): Long {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(path)
            val f = ex.getTrackFormat(audioTrack(ex))
            return if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) / 1000 else throw unreadable()
        } finally { ex.release() }
    }

    override fun chunk(path: String, startMs: Long, lengthMs: Long): ByteArray {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            ex.setDataSource(path)
            val track = audioTrack(ex)
            val format = ex.getTrackFormat(track)
            ex.selectTrack(track)
            ex.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()

            val pcm = ByteArrayOutputStream(lengthMs.toInt() * 32)
            val resampler = Resampler(pcm)
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                        else { codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    o >= 0 -> {
                        val shorts = codec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val frames = info.size / 2 / channels
                        for (k in 0 until frames) {
                            val t = (info.presentationTimeUs - startMs * 1000) / 1_000_000.0 + k.toDouble() / rate
                            if (t < 0) continue
                            if (t * 1000 >= lengthMs) { outputDone = true; break }
                            var sum = 0
                            for (c in 0 until channels) sum += shorts.get(k * channels + c)
                            resampler.push(sum / channels.toDouble(), t)
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            return wav(pcm.toByteArray())
        } finally {
            runCatching { codec?.stop() }; runCatching { codec?.release() }; ex.release()
        }
    }

    /** Média simples das amostras que caem em cada fatia de 1/16000 s (filtro de caixa; suficiente para fala). */
    private class Resampler(private val out: ByteArrayOutputStream) {
        private var bin = 0L; private var sum = 0.0; private var n = 0; private var last = 0.0
        fun push(sample: Double, t: Double) {
            val b = (t * OUT_RATE).toLong()
            while (bin < b) { emit(if (n > 0) sum / n else last); sum = 0.0; n = 0; bin++ }
            sum += sample; n++; last = sample
        }
        private fun emit(v: Double) { val s = v.toInt().coerceIn(-32768, 32767); out.write(s and 0xff); out.write(s shr 8 and 0xff) }
    }

    private fun audioTrack(ex: MediaExtractor): Int =
        (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: throw unreadable()

    private fun unreadable() = TranscriptionException("Não consegui ler o áudio desta gravação.", retryable = false)

    private fun wav(pcm: ByteArray): ByteArray {
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(OUT_RATE).putInt(OUT_RATE * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(pcm.size)
        return h.array() + pcm
    }

    private companion object { const val OUT_RATE = 16_000 }
}
