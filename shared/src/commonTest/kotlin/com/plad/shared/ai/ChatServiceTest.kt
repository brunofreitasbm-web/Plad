package com.plad.shared.ai

import com.plad.shared.model.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ChatServiceTest {
    @Test fun oneRecordingUsesWholeTranscriptAsCache() = runTest {
        val repo = FakeRecordings().apply {
            recs[1] = Recording(1, "Reunião", 0); segs[1] = listOf(Segment(1, "Ana", 61_000, 70_000, "preço é 10 mil"))
        }
        val llm = FakeLlm(mutableListOf("resposta"))
        assertEquals("resposta", ChatService(llm, repo).ask("qual o preço?", 1))
        assertTrue("[1:01] Ana: preço é 10 mil" in llm.calls[0].third!!)
    }

    @Test fun allRecordingsCitesRecordingDateAndMinute() = runTest {
        val repo = FakeRecordings().apply {
            recs[2] = Recording(2, "Cliente X", 1_766_232_000_000)   // 20/12/2025
            hits = listOf(SearchHit(2, 125_000, "fechamos em março"))
        }
        val llm = FakeLlm(mutableListOf("ok"))
        ChatService(llm, repo).ask("quando fechamos?", null)
        val u = llm.calls[0].second
        assertTrue("#2" in u && "Cliente X" in u && "20/12/2025" in u && "2:05" in u)
    }

    @Test fun noHitsDoesNotCallClaude() = runTest {
        val llm = FakeLlm(mutableListOf())
        ChatService(llm, FakeRecordings()).ask("x", null)
        assertEquals(0, llm.calls.size)
    }

    @Test fun naturalQuestionMatchesByKeywordsAndRanksByRelevance() = runTest {
        val repo = FakeRecordings().apply {
            recs[1] = Recording(1, "A", 0); recs[2] = Recording(2, "B", 0)
            corpus = listOf(SearchHit(1, 1000, "o prazo é sexta"), SearchHit(2, 2000, "ficou combinado que o prazo é sexta"))
        }
        assertTrue(repo.search("O que ficou combinado sobre o prazo?").isEmpty())   // AND da frase inteira não casa
        val llm = FakeLlm(mutableListOf("ok"))
        ChatService(llm, repo).ask("O que ficou combinado sobre o prazo?", null)
        val u = llm.calls.single().second
        assertTrue("combinado que o prazo" in u && "o prazo é sexta" in u)
        assertTrue(u.indexOf("#2") < u.indexOf("#1"))    // casa duas palavras: vem antes
    }

    @Test fun questionWithOnlyStopwordsStillSearches() = runTest {
        val repo = FakeRecordings().apply { recs[1] = Recording(1, "A", 0); corpus = listOf(SearchHit(1, 0, "o que")) }
        val llm = FakeLlm(mutableListOf("ok"))
        ChatService(llm, repo).ask("o que?", null)
        assertEquals(1, llm.calls.size)
    }
}
