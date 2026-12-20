package com.plad.shared.ai

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.serialization.json.*

/**
 * DeepSeek no formato OpenAI (`/chat/completions`). Por dentro o app fala o formato do Claude (blocos `text`/`tool_use`/`tool_result`,
 * que o KnowledgeAgent monta); aqui as mensagens são traduzidas para o formato OpenAI na ida e de volta na resposta.
 * A chave é lida a cada chamada e nunca vai para log nem para mensagem de erro.
 */
class DeepSeekLlm(
    private val http: HttpClient,
    private val apiKey: () -> String,
    private val model: () -> String,
    private val thinking: () -> Boolean = { false },
    private val baseUrl: String = "https://api.deepseek.com",
) : ToolLlm {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun complete(system: String, user: String, cachedContext: String?, maxTokens: Int): String =
        chat(system, listOf(ClaudeLlm.userMessage(user)), emptyList(), cachedContext, maxTokens).text

    override suspend fun chat(system: String, messages: List<JsonObject>, tools: List<JsonObject>, cachedContext: String?, maxTokens: Int): ToolTurn {
        val key = apiKey().trim()
        if (key.isEmpty()) throw ClaudeException(null, "Falta a chave do DeepSeek em Ajustes. Cole a chave em Ajustes → Conexões.")
        // Sem cache_control (é do Claude): o cache do DeepSeek é automático e vale para o prefixo, então o contexto vai primeiro, igual ao ClaudeLlm.
        val sys = if (cachedContext != null) ClaudeLlm.CACHED_SYSTEM else system
        val msgs = toOpenAi(messages).toMutableList()
        if (cachedContext != null) {
            val first = msgs[0]
            msgs[0] = buildJsonObject { put("role", "user"); put("content", cachedContext + "\n\n" + system + "\n\n" + first["content"]!!.jsonPrimitive.content) }
        }
        // O modo json_object exige a palavra "json" no prompt; as regras do relatório (ReportPrompts.RULES) já pedem JSON.
        // shortcut: o modo JSON liga quando o prompt de sistema pede JSON (só o relatório pede); o chat livre e o agente seguem em texto.
        val wantsJson = tools.isEmpty() && "JSON" in system
        val body = buildJsonObject {
            put("model", model())
            put("max_tokens", maxTokens)
            put("messages", JsonArray(listOf(buildJsonObject { put("role", "system"); put("content", sys) }) + msgs))
            put("thinking", buildJsonObject { put("type", if (thinking()) "enabled" else "disabled") })
            if (wantsJson) put("response_format", buildJsonObject { put("type", "json_object") })
            if (tools.isNotEmpty()) put("tools", JsonArray(tools.map(::toolDef)))
        }
        val res = http.post("$baseUrl/chat/completions") {
            header("Authorization", "Bearer $key")
            setBody(TextContent(body.toString(), ContentType.Application.Json))
        }
        val text = res.bodyAsText()
        if (!res.status.isSuccess()) {
            val msg = runCatching { json.parseToJsonElement(text).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content }.getOrNull() ?: text.take(200)
            val s = res.status.value
            val hint = when (s) { 401 -> " Confira a chave do DeepSeek em Ajustes."; 402 -> " Parece que o saldo do DeepSeek acabou."; else -> "" }
            throw ClaudeException(s, "O DeepSeek respondeu $s: $msg.$hint", retryable = s == 429 || s >= 500)
        }
        val choice = json.parseToJsonElement(text).jsonObject["choices"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: throw ClaudeException(null, "O DeepSeek não devolveu resposta.", retryable = true)
        val finish = choice["finish_reason"]?.jsonPrimitive?.contentOrNull
        if (finish == "content_filter") throw ClaudeException(null, "O DeepSeek recusou responder a este conteúdo.")
        val msg = choice["message"]?.jsonObject ?: JsonObject(emptyMap())
        val blocks = mutableListOf<JsonElement>()
        msg["reasoning_content"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }?.let { r ->
            blocks += buildJsonObject { put("type", "thinking"); put("thinking", r) }
        }
        msg["content"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() }?.let { blocks += ClaudeLlm.textBlock(it) }
        (msg["tool_calls"] as? JsonArray).orEmpty().forEach { c ->
            val f = c.jsonObject["function"]!!.jsonObject
            val input = runCatching { json.parseToJsonElement(f["arguments"]?.jsonPrimitive?.contentOrNull.orEmpty()).jsonObject }.getOrDefault(JsonObject(emptyMap()))
            blocks += buildJsonObject {
                put("type", "tool_use"); put("id", c.jsonObject["id"]!!.jsonPrimitive.content)
                put("name", f["name"]!!.jsonPrimitive.content); put("input", input)
            }
        }
        return ToolTurn(JsonArray(blocks), finish)
    }

    private fun toolDef(t: JsonObject) = buildJsonObject {
        put("type", "function")
        put("function", buildJsonObject {
            put("name", t["name"]!!); put("description", t["description"] ?: JsonPrimitive(""))
            put("parameters", t["input_schema"] ?: buildJsonObject { put("type", "object") })
        })
    }

    /** Mensagens no formato do Claude -> formato OpenAI. Textos viram string; tool_use vira tool_calls; tool_result vira mensagem role "tool". */
    private fun toOpenAi(messages: List<JsonObject>): List<JsonObject> = messages.flatMap { m ->
        val role = m["role"]!!.jsonPrimitive.content
        val c = m["content"]
        val blocks = (c as? JsonArray)?.filterIsInstance<JsonObject>()
        fun type(b: JsonObject) = b["type"]?.jsonPrimitive?.content
        when {
            blocks == null -> listOf(m)
            role == "assistant" -> listOf(buildJsonObject {
                put("role", "assistant")
                put("content", blocks.filter { type(it) == "text" }.joinToString("") { it["text"]!!.jsonPrimitive.content })
                // Com raciocínio ligado, o DeepSeek exige devolver o reasoning_content junto das chamadas de ferramenta.
                blocks.firstOrNull { type(it) == "thinking" }?.let { put("reasoning_content", it["thinking"]!!) }
                val calls = blocks.filter { type(it) == "tool_use" }
                if (calls.isNotEmpty()) put("tool_calls", JsonArray(calls.map { u ->
                    buildJsonObject {
                        put("id", u["id"]!!); put("type", "function")
                        put("function", buildJsonObject { put("name", u["name"]!!); put("arguments", (u["input"] ?: JsonObject(emptyMap())).toString()) })
                    }
                }))
            })
            else -> {
                val results = blocks.filter { type(it) == "tool_result" }.map {
                    buildJsonObject { put("role", "tool"); put("tool_call_id", it["tool_use_id"]!!); put("content", it["content"]?.jsonPrimitive?.contentOrNull.orEmpty()) }
                }
                val texts = blocks.filter { type(it) == "text" }.joinToString("\n\n") { it["text"]!!.jsonPrimitive.content }
                results + if (texts.isEmpty()) emptyList() else listOf(buildJsonObject { put("role", "user"); put("content", texts) })
            }
        }
    }
}
