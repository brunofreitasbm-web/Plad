package com.plad.shared.net

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class DeepSeekTranscriberTest {
    private class FakeChunker(val dur: Long) : AudioChunker {
        val chunks = mutableListOf<Pair<Long, Long>>()
        override fun durationMs(path: String) = dur
        override fun chunk(path: String, startMs: Long, lengthMs: Long): ByteArray { chunks += startMs to lengthMs; return byteArrayOf(startMs.toByte()) }
    }
    private class MemStore(var v: String? = null) : AsrProgressStore {
        override fun load() = v; override fun save(json: String) { v = json }; override fun clear() { v = null }
    }
    private fun client(vararg statuses: Int, calls: MutableList<Int> = mutableListOf()): HttpClient {
        var n = 0
        return HttpClient(MockEngine {
            calls += n
            val s = statuses[minOf(n, statuses.lastIndex)]; n++
            val body = if (s == 200) """{"request_id":"r","text":"trecho ${n}","duration_ms":1}""" else """{"error":{"message":"falhou"}}"""
            respond(ByteReadChannel(body), HttpStatusCode.fromValue(s), headersOf(HttpHeaders.ContentType, "application/json"))
        })
    }
    private fun tr(c: HttpClient, ch: FakeChunker, key: String = "k") = DeepSeekTranscriber(c, { key }, ch, { 100 }, retryDelaysMs = listOf(0, 0))

    @Test fun cutsSequentiallyAndOffsetsSegments() = runTest {
        val ch = FakeChunker(250_000)
        val r = tr(client(200), ch).transcribeFile("a.m4a", MemStore(), Long.MAX_VALUE)!!
        assertEquals(listOf(0L to 100_000L, 100_000L to 100_000L, 200_000L to 50_000L), ch.chunks)
        assertEquals(listOf(0L, 100_000L, 200_000L), r.segments.map { it.startMs })
        assertEquals(listOf(100_000L, 200_000L, 250_000L), r.segments.map { it.endMs })
        assertTrue(r.segments.all { it.speaker == "Voz" }); assertEquals("trecho 1", r.segments[0].text)
    }

    @Test fun retriesBusyThenSucceeds() = runTest {
        val calls = mutableListOf<Int>()
        val r = tr(client(503, 429, 200, calls = calls), FakeChunker(50_000)).transcribeFile("a", MemStore(), Long.MAX_VALUE)!!
        assertEquals(3, calls.size); assertEquals(1, r.segments.size)
    }

    @Test fun busyForeverIsRetryableAndKeepsProgress() = runTest {
        val store = MemStore()
        val e = assertFailsWith<TranscriptionException> { tr(client(200, 503), FakeChunker(250_000)).transcribeFile("a", store, Long.MAX_VALUE) }
        assertTrue(e.retryable && "trecho 2 de 3" in e.message!!)
        assertNotNull(store.v)
    }

    @Test fun badRequestAndTooLargeAreDefinitiveAndClearProgress() = runTest {
        for (s in listOf(400, 413)) {
            val calls = mutableListOf<Int>(); val store = MemStore()
            val e = assertFailsWith<TranscriptionException> { tr(client(s, calls = calls), FakeChunker(50_000)).transcribeFile("a", store, Long.MAX_VALUE) }
            assertFalse(e.retryable); assertEquals(1, calls.size); assertNull(store.v)
        }
    }

    @Test fun budgetStopsAndResumeSkipsDoneChunks() = runTest {
        val store = MemStore(); val ch = FakeChunker(250_000)
        assertNull(tr(client(200), ch).transcribeFile("a", store, 0))
        assertEquals(1, ch.chunks.size)
        val ch2 = FakeChunker(250_000)
        val r = tr(client(200), ch2).transcribeFile("a", store, Long.MAX_VALUE)!!
        assertEquals(listOf(100_000L, 200_000L), ch2.chunks.map { it.first })
        assertEquals(3, r.segments.size); assertNull(store.v)
    }

    @Test fun emptyKeyFailsInPortuguese() = runTest {
        val e = assertFailsWith<TranscriptionException> { tr(client(200), FakeChunker(1000), key = " ").transcribeFile("a", MemStore(), 1) }
        assertTrue("Falta a chave do DeepSeek" in e.message!!); assertFalse(e.retryable)
    }
}
