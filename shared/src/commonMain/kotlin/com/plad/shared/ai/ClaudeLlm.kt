package com.plad.shared.ai

import com.plad.shared.model.Llm
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.serialization.json.*

class ClaudeException(val status: Int?, message: String, val retryable: Boolean = false) : Exception(message)

class ToolCall(val id: String, val name: String, val input: JsonObject)

/** Um turno do Claude: [content] vai de volta intacto na próxima chamada (inclui blocos de raciocínio). */
class ToolTurn(val content: JsonArray, val stopReason: String?) {
    private val blocks get() = content.filterIsInstance<JsonObject>()
    val text: String get() = blocks.filter { it["type"]?.jsonPrimitive?.content == "text" }
        .joinToString("") { it["text"]?.jsonPrimitive?.content.orEmpty() }
    val toolCalls: List<ToolCall> get() = blocks.filter { it["type"]?.jsonPrimitive?.content == "tool_use" }
        .map { ToolCall(it["id"]!!.jsonPrimitive.content, it["name"]!!.jsonPrimitive.content, it["input"]?.jsonObject ?: JsonObject(emptyMap())) }
}

/** Llm com uso de ferramentas (API de mensagens). `Llm` é o contrato fixo; o agente de glossário exige esta extensão. */
interface ToolLlm : Llm {
    suspend fun chat(system: String, messages: List<JsonObject>, tools: List<JsonObject>, cachedContext: String?, maxTokens: Int = 4096): ToolTurn
}

/** Cliente com prazos longos: relatórios de 1h30 levam minutos para voltar. */
fun claudeHttpClient() = HttpClient { install(HttpTimeout) { requestTimeoutMillis = 600_000; socketTimeoutMillis = 600_000 } }

class ClaudeLlm(
    private val http: HttpClient,
    private val apiKey: () -> String,
    private val model: () -> String,
) : ToolLlm {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun complete(system: String, user: String, cachedContext: String?, maxTokens: Int): String =
        chat(system, listOf(userMessage(user)), emptyList(), cachedContext, maxTokens).text

    override suspend fun chat(system: String, messages: List<JsonObject>, tools: List<JsonObject>, cachedContext: String?, maxTokens: Int): ToolTurn {
        val key = apiKey().trim()
        if (key.isEmpty()) throw ClaudeException(null, "Chave do Claude não configurada. Cole a chave em Ajustes → Conexões.")
        // Com contexto em cache, o prefixo (system fixo + transcrição) é idêntico entre análise, glossário e chat; a instrução vai depois dele.
        val sys = if (cachedContext != null) CACHED_SYSTEM else system
        val msgs = if (cachedContext == null) messages else listOf(withCache(messages.first(), cachedContext, system)) + messages.drop(1)
        val body = buildJsonObject {
            put("model", model())
            put("max_tokens", maxTokens)
            put("system", sys)
            put("messages", JsonArray(msgs))
            if (tools.isNotEmpty()) put("tools", JsonArray(tools))
        }
        val res = http.post("https://api.anthropic.com/v1/messages") {
            header("x-api-key", key)
            header("anthropic-version", "2023-06-01")
            setBody(TextContent(body.toString(), ContentType.Application.Json))
        }
        val text = res.bodyAsText()
        if (!res.status.isSuccess()) {
            val msg = runCatching { json.parseToJsonElement(text).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content }.getOrNull() ?: text.take(200)
            val s = res.status.value
            throw ClaudeException(s, "O Claude respondeu $s: $msg", retryable = s == 429 || s >= 500)
        }
        val obj = json.parseToJsonElement(text).jsonObject
        val stop = obj["stop_reason"]?.jsonPrimitive?.contentOrNull
        if (stop == "refusal") throw ClaudeException(null, "O Claude recusou responder a este conteúdo.")
        return ToolTurn(obj["content"]?.jsonArray ?: JsonArray(emptyList()), stop)
    }

    private fun withCache(first: JsonObject, cached: String, instruction: String): JsonObject {
        val c = first["content"]!!
        val blocks = if (c is JsonArray) c.toList() else listOf(textBlock(c.jsonPrimitive.content))
        val pre = buildJsonObject {
            put("type", "text"); put("text", cached)
            put("cache_control", buildJsonObject { put("type", "ephemeral") })
        }
        return buildJsonObject {
            put("role", first["role"]!!)
            put("content", JsonArray(listOf<JsonElement>(pre, textBlock(instruction)) + blocks))
        }
    }

    companion object {
        const val CACHED_SYSTEM = "Você é o assistente do Plad, um app que transforma conversas gravadas em conhecimento. Responda em português do Brasil."
        fun textBlock(t: String) = buildJsonObject { put("type", "text"); put("text", t) }
        fun userMessage(t: String) = buildJsonObject { put("role", "user"); put("content", t) }
    }
}
