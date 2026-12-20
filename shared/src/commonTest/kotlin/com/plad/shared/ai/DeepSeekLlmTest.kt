package com.plad.shared.ai

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.client.request.HttpRequestData
import io.ktor.http.*
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

class DeepSeekLlmTest {
    private fun llm(status: HttpStatusCode, body: String, seen: MutableList<HttpRequestData> = mutableListOf(), key: String = "k", thinking: Boolean = false) =
        DeepSeekLlm(HttpClient(MockEngine { seen += it; respond(ByteReadChannel(body), status, headersOf(HttpHeaders.ContentType, "application/json")) }), { key }, { "deepseek-flash" }, { thinking })
    private fun bodyOf(r: HttpRequestData) = Json.parseToJsonElement((r.body as io.ktor.http.content.TextContent).text).jsonObject
    private val ok = """{"choices":[{"message":{"content":"{\"titulo\":\"x\"}"},"finish_reason":"stop"}]}"""

    @Test fun completeSendsJsonModeAndBearerWithoutCacheControl() = runTest {
        val seen = mutableListOf<HttpRequestData>()
        val out = llm(HttpStatusCode.OK, ok, seen).complete("Responda com JSON.", "gere", "TRANSCRICAO")
        assertEquals("""{"titulo":"x"}""", out)
        val r = seen.single(); val b = bodyOf(r)
        assertEquals("Bearer k", r.headers["Authorization"]); assertEquals("https://api.deepseek.com/chat/completions", r.url.toString())
        assertEquals("json_object", b["response_format"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("disabled", b["thinking"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        val msgs = b["messages"]!!.jsonArray
        assertEquals("system", msgs[0].jsonObject["role"]!!.jsonPrimitive.content)
        assertTrue(msgs[1].jsonObject["content"]!!.jsonPrimitive.content.startsWith("TRANSCRICAO"))
        assertFalse("cache_control" in b.toString())
    }

    @Test fun plainChatIsNotForcedToJson() = runTest {
        val seen = mutableListOf<HttpRequestData>()
        llm(HttpStatusCode.OK, ok, seen).complete("Responda curto.", "oi")
        assertNull(bodyOf(seen.single())["response_format"])
    }

    @Test fun toolLoopRoundTripsToOpenAiFormat() = runTest {
        val seen = mutableListOf<HttpRequestData>()
        val reply = """{"choices":[{"message":{"content":null,"tool_calls":[{"id":"c1","type":"function","function":{"name":"buscar","arguments":"{\"termo\":\"CPL\"}"}}]},"finish_reason":"tool_calls"}]}"""
        val l = llm(HttpStatusCode.OK, reply, seen)
        val tool = buildJsonObject { put("name", "buscar"); put("description", "d"); put("input_schema", buildJsonObject { put("type", "object") }) }
        val turn = l.chat("sys", listOf(ClaudeLlm.userMessage("oi")), listOf(tool), null)
        val call = turn.toolCalls.single()
        assertEquals("c1", call.id); assertEquals("buscar", call.name); assertEquals("CPL", call.input["termo"]!!.jsonPrimitive.content)
        assertEquals("function", bodyOf(seen[0])["tools"]!!.jsonArray[0].jsonObject["type"]!!.jsonPrimitive.content)

        val history = listOf(
            ClaudeLlm.userMessage("oi"),
            buildJsonObject { put("role", "assistant"); put("content", turn.content) },
            buildJsonObject { put("role", "user"); put("content", JsonArray(listOf(buildJsonObject { put("type", "tool_result"); put("tool_use_id", "c1"); put("content", "achei") }))) },
        )
        l.chat("sys", history, listOf(tool), null)
        val msgs = bodyOf(seen[1])["messages"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("system", "user", "assistant", "tool"), msgs.map { it["role"]!!.jsonPrimitive.content })
        assertEquals("c1", msgs[2]["tool_calls"]!!.jsonArray[0].jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals("c1", msgs[3]["tool_call_id"]!!.jsonPrimitive.content); assertEquals("achei", msgs[3]["content"]!!.jsonPrimitive.content)
    }

    @Test fun emptyKeyIsClearPortugueseError() = runTest {
        val e = assertFailsWith<ClaudeException> { llm(HttpStatusCode.OK, ok, key = " ").complete("s", "u") }
        assertTrue("Falta a chave do DeepSeek em Ajustes" in e.message!!)
    }

    @Test fun retryableOnlyFor429And5xxAndNeverLeaksKey() = runTest {
        val e = assertFailsWith<ClaudeException> { llm(HttpStatusCode.ServiceUnavailable, """{"error":{"message":"busy"}}""", key = "segredo123").complete("s", "u") }
        assertTrue(e.retryable && "503" in e.message!! && "busy" in e.message!!); assertFalse("segredo123" in e.message!!)
        assertFalse(assertFailsWith<ClaudeException> { llm(HttpStatusCode.Unauthorized, "{}").complete("s", "u") }.retryable)
    }

    @Test fun thinkingSettingIsSent() = runTest {
        val seen = mutableListOf<HttpRequestData>()
        llm(HttpStatusCode.OK, ok, seen, thinking = true).complete("s", "u")
        assertEquals("enabled", bodyOf(seen.single())["thinking"]!!.jsonObject["type"]!!.jsonPrimitive.content)
    }
}
