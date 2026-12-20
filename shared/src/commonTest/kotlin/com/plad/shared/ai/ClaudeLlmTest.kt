package com.plad.shared.ai

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import kotlin.test.*

class ClaudeLlmTest {
    private fun client(status: HttpStatusCode, body: String, seen: MutableList<io.ktor.client.request.HttpRequestData> = mutableListOf()) =
        HttpClient(MockEngine { seen += it; respond(ByteReadChannel(body), status, headersOf(HttpHeaders.ContentType, "application/json")) })

    @Test fun sendsCachedContextAndReadsText() = runTest {
        val seen = mutableListOf<io.ktor.client.request.HttpRequestData>()
        val llm = ClaudeLlm(client(HttpStatusCode.OK, """{"content":[{"type":"text","text":"oi"}],"stop_reason":"end_turn"}""", seen), { "k" }, { "claude-opus-5-5" })
        assertEquals("oi", llm.complete("sys", "pergunta", "TRANSCRICAO"))
        val req = seen.single()
        assertEquals("k", req.headers["x-api-key"])
        assertEquals("2023-06-01", req.headers["anthropic-version"])
        val body = Json.parseToJsonElement((req.body as io.ktor.http.content.TextContent).text).jsonObject
        val blocks = body["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonArray
        assertEquals("TRANSCRICAO", blocks[0].jsonObject["text"]!!.jsonPrimitive.content)
        assertEquals("ephemeral", blocks[0].jsonObject["cache_control"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("claude-opus-5-5", body["model"]!!.jsonPrimitive.content)
    }

    @Test fun emptyKeyIsClearError() = runTest {
        val e = assertFailsWith<ClaudeException> { ClaudeLlm(client(HttpStatusCode.OK, "{}"), { " " }, { "m" }).complete("s", "u") }
        assertTrue("Chave do Claude" in e.message!!)
    }

    @Test fun httpErrorHasUsefulMessageWithoutKey() = runTest {
        val e = assertFailsWith<ClaudeException> {
            ClaudeLlm(client(HttpStatusCode.TooManyRequests, """{"error":{"message":"rate limited"}}"""), { "segredo123" }, { "m" }).complete("s", "u")
        }
        assertTrue(e.retryable && "429" in e.message!! && "rate limited" in e.message!!)
        assertFalse("segredo123" in e.message!!)
    }
}
