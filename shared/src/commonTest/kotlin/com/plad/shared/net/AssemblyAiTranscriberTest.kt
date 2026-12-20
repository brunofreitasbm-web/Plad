package com.plad.shared.net

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AssemblyAiTranscriberTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val done = """{"id":"t1","status":"completed","utterances":[
        {"speaker":"A","start":1200,"end":4500,"text":"Vamos falar da proposta."},
        {"speaker":"B","start":4600,"end":6000,"text":"Fechado."}]}"""

    @Test fun transcribesAndMapsUtterances() = runTest {
        var transcriptBody = ""
        var polls = 0
        val engine = MockEngine { req ->
            val path = req.url.encodedPath
            when {
                path == "/v2/upload" -> respond("""{"upload_url":"https://cdn/x"}""", HttpStatusCode.OK, jsonHeaders)
                path == "/v2/transcript" && req.method == HttpMethod.Post -> {
                    transcriptBody = req.body.toByteArray().decodeToString()
                    respond("""{"id":"t1","status":"queued"}""", HttpStatusCode.OK, jsonHeaders)
                }
                else -> respond(if (polls++ == 0) """{"id":"t1","status":"processing"}""" else done, HttpStatusCode.OK, jsonHeaders)
            }
        }
        val r = AssemblyAiTranscriber(HttpClient(engine), { "k" }).transcribe(ByteArray(3), listOf("CPL"), 3)
        assertEquals("t1", r.remoteId)
        assertEquals(listOf("Falante A", "Falante B"), r.segments.map { it.speaker })
        assertEquals(1200L, r.segments[0].startMs); assertEquals(4500L, r.segments[0].endMs)
        assertTrue("\"language_code\":\"pt\"" in transcriptBody && "\"word_boost\":[\"CPL\"]" in transcriptBody)
        assertTrue("\"speakers_expected\":3" in transcriptBody && "\"speaker_labels\":true" in transcriptBody)
    }

    @Test fun client4xxBecomesUsefulError() = runTest {
        val engine = MockEngine { respond("""{"error":"Invalid API key"}""", HttpStatusCode.Unauthorized, jsonHeaders) }
        val e = assertFailsWith<TranscriptionException> { AssemblyAiTranscriber(HttpClient(engine), { "bad" }).transcribe(ByteArray(1), emptyList(), null) }
        assertTrue("401" in e.message!! && "Invalid API key" in e.message!! && "bad" !in e.message!!)
    }

    @Test fun emptyKeyFailsClearlyWithoutCallingNetwork() = runTest {
        val engine = MockEngine { error("não deveria chamar a rede") }
        val e = assertFailsWith<TranscriptionException> { AssemblyAiTranscriber(HttpClient(engine), { " " }).transcribe(ByteArray(1), emptyList(), null) }
        assertTrue("chave" in e.message!!)
    }

    @Test fun deleteRemoteCallsDelete() = runTest {
        var method: HttpMethod? = null; var path = ""
        val engine = MockEngine { method = it.method; path = it.url.encodedPath; respond("{}", HttpStatusCode.OK, jsonHeaders) }
        AssemblyAiTranscriber(HttpClient(engine), { "k" }).deleteRemote("t1")
        assertEquals(HttpMethod.Delete, method); assertEquals("/v2/transcript/t1", path)
    }
}
