package com.plad.shared.net

import com.plad.shared.model.Segment
import com.plad.shared.model.Transcriber
import com.plad.shared.model.TranscriptResult
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** [retryable] false = tentar de novo não adianta (chave errada, pedido recusado). */
class TranscriptionException(message: String, val retryable: Boolean = true) : Exception(message)

/** A chave é lida a cada chamada e nunca vai para log nem para mensagem de erro. */
class AssemblyAiTranscriber(
    private val http: HttpClient,
    private val apiKey: () -> String,
    private val baseUrl: String = "https://api.assemblyai.com",
    private val maxWaitMs: Long = 90 * 60_000L,
) : Transcriber {
    private val json = Json { ignoreUnknownKeys = true }

    // shortcut: o contrato Transcriber recebe ByteArray, então o áudio inteiro (até ~60 MB) fica na memória durante o envio.
    override suspend fun transcribe(audio: ByteArray, vocabulary: List<String>, maxSpeakers: Int?): TranscriptResult {
        val key = key()
        val up = http.post("$baseUrl/v2/upload") {
            header("authorization", key); contentType(ContentType.Application.OctetStream); setBody(audio)
        }
        val uploadUrl = obj(up, "enviar o áudio")["upload_url"]?.jsonPrimitive?.contentOrNull
            ?: throw TranscriptionException("AssemblyAI não devolveu o endereço do áudio enviado.")
        val body = buildJsonObject {
            put("audio_url", uploadUrl)
            put("language_code", "pt")
            put("speaker_labels", true)
            if (vocabulary.isNotEmpty()) put("word_boost", buildJsonArray { vocabulary.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
            if (maxSpeakers != null && maxSpeakers > 0) put("speakers_expected", maxSpeakers)
        }
        val created = http.post("$baseUrl/v2/transcript") {
            header("authorization", key); contentType(ContentType.Application.Json); setBody(body.toString())
        }
        val id = obj(created, "criar a transcrição")["id"]?.jsonPrimitive?.contentOrNull
            ?: throw TranscriptionException("AssemblyAI não devolveu o número da transcrição.")

        var waited = 0L
        var step = 2_000L
        while (true) {
            val t = obj(http.get("$baseUrl/v2/transcript/$id") { header("authorization", key) }, "consultar a transcrição")
            when (t["status"]?.jsonPrimitive?.contentOrNull) {
                "completed" -> return TranscriptResult(id, segments(t))
                "error" -> throw TranscriptionException("AssemblyAI não conseguiu transcrever: ${t["error"]?.jsonPrimitive?.contentOrNull ?: "erro desconhecido"}")
            }
            if (waited >= maxWaitMs) throw TranscriptionException("A transcrição demorou demais; vamos tentar de novo mais tarde.")
            delay(step); waited += step
            step = minOf(step * 3 / 2, 30_000L)
        }
    }

    override suspend fun deleteRemote(remoteId: String) {
        val r = http.delete("$baseUrl/v2/transcript/$remoteId") { header("authorization", key()) }
        if (!r.status.isSuccess() && r.status.value != 404) fail(r, "apagar a cópia no AssemblyAI")
    }

    private fun key() = apiKey().trim().ifEmpty { throw TranscriptionException("Falta a chave do AssemblyAI. Cole a chave em Ajustes > Conexões.", retryable = false) }

    private fun segments(t: JsonObject): List<Segment> =
        (t["utterances"] as? JsonArray).orEmpty().map { u ->
            val o = u.jsonObject
            Segment(0, "Falante ${o["speaker"]?.jsonPrimitive?.contentOrNull ?: "?"}",
                o["start"]?.jsonPrimitive?.longOrNull ?: 0, o["end"]?.jsonPrimitive?.longOrNull ?: 0,
                o["text"]?.jsonPrimitive?.contentOrNull.orEmpty())
        }

    private suspend fun obj(r: HttpResponse, what: String): JsonObject {
        if (!r.status.isSuccess()) fail(r, what)
        return json.parseToJsonElement(r.bodyAsText()).jsonObject
    }

    private suspend fun fail(r: HttpResponse, what: String): Nothing {
        val detail = runCatching { json.parseToJsonElement(r.bodyAsText()).jsonObject["error"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        val hint = when (r.status.value) {
            401, 403 -> " Confira a chave do AssemblyAI em Ajustes."
            402 -> " Parece que o saldo do AssemblyAI acabou."
            429 -> " Muitos pedidos seguidos; tente de novo em alguns minutos."
            else -> ""
        }
        throw TranscriptionException("Falha ao $what (HTTP ${r.status.value}${detail?.let { ": $it" } ?: ""}).$hint", retryable = r.status.value >= 500 || r.status.value in listOf(408, 429))
    }
}
