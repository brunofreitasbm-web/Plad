package com.plad.shared.net

import com.plad.shared.audio.SilenceOptions
import com.plad.shared.audio.SilenceTrimmer
import com.plad.shared.model.Segment
import com.plad.shared.model.Transcriber
import com.plad.shared.model.TranscriptResult
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.TimeSource

/** Corta e decodifica o áudio. A implementação Android usa MediaExtractor + MediaCodec. */
interface AudioChunker {
    fun durationMs(path: String): Long
    /** WAV PCM 16 kHz mono 16 bits com o trecho [startMs, startMs + lengthMs) do arquivo. */
    fun chunk(path: String, startMs: Long, lengthMs: Long): ByteArray
}

/** Onde o progresso é guardado entre execuções do worker (um arquivo JSON por gravação). */
interface AsrProgressStore {
    fun load(): String?
    fun save(json: String)
    fun clear()
}

@Serializable
internal data class AsrProgress(val chunkMs: Long, val texts: List<String> = emptyList())

/**
 * Voz para texto do DeepSeek: sem streaming, no máximo 120 s / 8 MiB por arquivo e sem separação de falantes.
 * O áudio é cortado em pedaços de [chunkSec] segundos, enviados um a um; nada fica guardado no serviço (não há o que apagar).
 */
class DeepSeekTranscriber(
    private val http: HttpClient,
    private val apiKey: () -> String,
    private val chunker: AudioChunker,
    private val chunkSec: () -> Int,
    private val baseUrl: String = "https://api.deepseek.com",
    private val retryDelaysMs: List<Long> = listOf(5_000, 15_000, 45_000),
    /** Não nulo: silêncio longo é cortado de cada pedaço antes do envio (pedaço todo mudo nem é enviado). */
    private val trim: () -> SilenceOptions? = { null },
) : Transcriber {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun transcribe(audio: ByteArray, vocabulary: List<String>, maxSpeakers: Int?): TranscriptResult =
        throw TranscriptionException("O DeepSeek transcreve a partir do arquivo de áudio (transcribeFile).", retryable = false)

    override suspend fun deleteRemote(remoteId: String) = Unit   // envio direto: o DeepSeek não guarda cópia do áudio

    /** null = ainda faltam pedaços (o progresso foi salvo; chame de novo para continuar do pedaço seguinte). */
    suspend fun transcribeFile(path: String, store: AsrProgressStore, budgetMs: Long): TranscriptResult? {
        val key = apiKey().trim().ifEmpty { throw TranscriptionException("Falta a chave do DeepSeek em Ajustes. Cole a chave em Ajustes > Conexões.", retryable = false) }
        val duration = chunker.durationMs(path)
        val chunkMs = chunkSec().coerceIn(1, 110) * 1000L
        val total = ((duration + chunkMs - 1) / chunkMs).toInt()
        // Progresso de outro tamanho de pedaço não serve: recomeça.
        val texts = (store.load()?.let { runCatching { json.decodeFromString(AsrProgress.serializer(), it) }.getOrNull() }
            ?.takeIf { it.chunkMs == chunkMs && it.texts.size <= total }?.texts ?: emptyList()).toMutableList()
        val started = TimeSource.Monotonic.markNow()
        var sent = 0
        try {
            while (texts.size < total) {
                if (sent > 0 && started.elapsedNow().inWholeMilliseconds >= budgetMs) return null
                val i = texts.size
                val start = i * chunkMs
                val wav = prepare(chunker.chunk(path, start, minOf(chunkMs, duration - start)))
                texts += if (wav == null) "" else send(wav, key, i + 1, total)   // null = só silêncio: não gasta envio
                sent++
                store.save(json.encodeToString(AsrProgress.serializer(), AsrProgress(chunkMs, texts)))
            }
        } catch (e: TranscriptionException) {
            if (!e.retryable) store.clear()   // falha definitiva: uma nova tentativa do usuário recomeça limpa
            throw e
        }
        store.clear()
        // Um segmento por pedaço, com o deslocamento do pedaço; sem falante (o serviço não separa).
        val segments = texts.mapIndexedNotNull { i, t ->
            t.takeIf { it.isNotBlank() }?.let { Segment(0, SPEAKER, i * chunkMs, minOf((i + 1) * chunkMs, duration), it.trim()) }
        }
        return TranscriptResult("", segments)
    }

    /**
     * Corta o silêncio longo do pedaço. Os tempos seguem corretos porque cada texto continua preso aos limites do pedaço no
     * áudio original (o corte é só dentro do pedaço). Formato que não seja o WAV do app: segue como está.
     */
    private fun prepare(wav: ByteArray): ByteArray? {
        val o = trim() ?: return wav
        val (pcm, rate) = SilenceTrimmer.readWav(wav) ?: return wav
        val cut = SilenceTrimmer.cut(pcm, rate, o)
        return when {
            cut.allSilent -> null
            cut.removedSamples == 0 -> wav
            else -> SilenceTrimmer.writeWav(cut.pcm, rate)
        }
    }

    private suspend fun send(wav: ByteArray, key: String, n: Int, total: Int): String {
        var attempt = 0
        while (true) {
            val r = http.post("$baseUrl/v1/tools/asr") {
                header("Authorization", "Bearer $key")
                setBody(MultiPartFormDataContent(formData {
                    append("file", wav, Headers.build {
                        append(HttpHeaders.ContentType, "audio/wav"); append(HttpHeaders.ContentDisposition, "filename=\"audio.wav\"")
                    })
                }))
            }
            if (r.status.isSuccess()) return json.parseToJsonElement(r.bodyAsText()).jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val s = r.status.value
            if (s in WAIT_AND_RETRY && attempt < retryDelaysMs.size) { delay(retryDelaysMs[attempt++]); continue }
            throw failure(r, s, n, total)
        }
    }

    private suspend fun failure(r: HttpResponse, s: Int, n: Int, total: Int): TranscriptionException {
        val detail = runCatching { json.parseToJsonElement(r.bodyAsText()).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull }.getOrNull()
        val hint = when (s) {
            401, 403 -> " Confira a chave do DeepSeek em Ajustes."
            402 -> " Parece que o saldo do DeepSeek acabou."
            413 -> " O pedaço passou do limite de 8 MB; reduza o tamanho do pedaço em Ajustes."
            429, 503 -> " O DeepSeek está ocupado; tentaremos de novo."
            else -> ""
        }
        return TranscriptionException("Falha ao transcrever o trecho $n de $total no DeepSeek (HTTP $s${detail?.let { ": $it" } ?: ""}).$hint",
            retryable = s in WAIT_AND_RETRY || s >= 500)
    }

    companion object {
        const val SPEAKER = "Voz"
        private val WAIT_AND_RETRY = setOf(408, 429, 503, 504)
    }
}
