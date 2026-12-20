package com.plad.shared.knowledge

import com.plad.shared.ai.*
import com.plad.shared.model.*
import com.plad.shared.settings.KnowledgeSettings
import com.plad.shared.settings.MemorySettingsStore
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class KnowledgeAgentTest {
    private val rec = Recording(id = 1, title = "t", startedAt = 100)
    private val segs = listOf(Segment(1, "Ana", 0, 1, "O cê pê éle subiu. CPL, ou custo por lead, está alto."))
    private val g = FakeGlossary()
    private val st = MemorySettingsStore()

    private suspend fun run(vararg t: ToolTurn, s: List<Segment> = segs) = KnowledgeAgent(FakeToolLlm(t.toList() + done), g, st).learn(rec, s)

    @Test fun neverInventsExpansion() = runTest {
        run(toolUse("propor_termo", "termo" to "ARR", "expansao" to "Annual Recurring Revenue", "confianca" to "0.9"))
        assertNull(g.term("ARR").expansion)
    }

    @Test fun keepsExpansionWhenConversationSaysIt() = runTest {
        run(toolUse("propor_termo", "termo" to "CPL", "expansao" to "custo por lead", "confianca" to "0.9"))
        assertEquals("custo por lead", g.term("CPL").expansion)
    }

    @Test fun correctsOnlyConfirmedTerms() = runTest {
        g.upsert(GlossaryEntry(term = "CPL", status = TermStatus.SUGGESTED))
        val out1 = run(toolUse("corrigir_transcricao", "trecho" to "cê pê éle", "termo" to "CPL"))
        assertTrue("cê pê éle" in out1[0].text)
        g.upsert(g.term("CPL").copy(status = TermStatus.CONFIRMED))
        val out2 = run(toolUse("corrigir_transcricao", "trecho" to "cê pê éle", "termo" to "CPL"))
        assertTrue("O CPL subiu" in out2[0].text)
    }

    @Test fun learnedVariantIsAppliedInNextRecordingWithoutModel() = runTest {
        g.upsert(GlossaryEntry(term = "CPL", status = TermStatus.CONFIRMED, variants = listOf("cê pê éle")))
        assertTrue("O CPL subiu" in run(s = segs)[0].text)
    }

    @Test fun reappearanceSumsSeenAndLastSeen() = runTest {
        run(toolUse("propor_termo", "termo" to "CPL", "definicao" to "custo por lead", "confianca" to "0.9"))
        val rec2 = rec.copy(startedAt = 500)
        KnowledgeAgent(FakeToolLlm(listOf(toolUse("propor_termo", "termo" to "CPL", "definicao" to "Custo por lead.", "confianca" to "0.9"), done)), g, st).learn(rec2, segs)
        val e = g.term("CPL"); assertEquals(2, e.seen); assertEquals(500, e.lastSeen); assertEquals(100, e.firstSeen)
    }

    @Test fun ignoredNeverComesBack() = runTest {
        g.upsert(GlossaryEntry(term = "XPTO", status = TermStatus.IGNORED, seen = 1))
        run(toolUse("propor_termo", "termo" to "XPTO", "confianca" to "0.9"), toolUse("perguntar_ao_usuario", "termo" to "XPTO", "duvida" to "?"))
        assertEquals(TermStatus.IGNORED, g.term("XPTO").status); assertEquals(1, g.term("XPTO").seen)
    }

    @Test fun lowConfidenceIsNotSuggested() = runTest {
        run(toolUse("propor_termo", "termo" to "FOO", "confianca" to "0.1"))
        assertTrue(g.map.isEmpty())
    }

    @Test fun loopStopsAtMaxSteps() = runTest {
        st.set(KnowledgeSettings.maxSteps, 4)
        val llm = FakeToolLlm(listOf(toolUse("buscar_glossario", "termo" to "CPL")))
        KnowledgeAgent(llm, g, st).learn(rec, segs)
        assertEquals(4, llm.calls)
    }

    @Test fun defaultMaxStepsIsSix() = runTest {
        val llm = FakeToolLlm(listOf(toolUse("buscar_glossario", "termo" to "CPL")))
        KnowledgeAgent(llm, g, st).learn(rec, segs)
        assertEquals(6, llm.calls)
    }

    @Test fun promoterConfirmsAfterNSameDefinition() = runTest {
        st.set(KnowledgeSettings.confirmAfter, 2)
        fun propose() = KnowledgeAgent(FakeToolLlm(listOf(toolUse("propor_termo", "termo" to "SLA", "definicao" to "acordo de nível", "confianca" to "0.9"), done)), g, st)
        propose().learn(rec, segs); assertEquals(TermStatus.SUGGESTED, g.term("SLA").status)
        propose().learn(rec.copy(startedAt = 200), segs); assertEquals(TermStatus.CONFIRMED, g.term("SLA").status)
    }

    @Test fun differentDefinitionRestartsCount() = runTest {
        st.set(KnowledgeSettings.confirmAfter, 2)
        KnowledgeAgent(FakeToolLlm(listOf(toolUse("propor_termo", "termo" to "SLA", "definicao" to "a", "confianca" to "0.9"), done)), g, st).learn(rec, segs)
        KnowledgeAgent(FakeToolLlm(listOf(toolUse("propor_termo", "termo" to "SLA", "definicao" to "b", "confianca" to "0.9"), done)), g, st).learn(rec, segs)
        assertEquals(TermStatus.SUGGESTED, g.term("SLA").status)
    }

    @Test fun promoterCanBeDisabledAndNeverTouchesIgnored() {
        st.set(KnowledgeSettings.autoConfirm, false)
        assertEquals(TermStatus.SUGGESTED, TermPromoter(st).promote(GlossaryEntry(term = "a", seen = 9)).status)
        st.reset(KnowledgeSettings.autoConfirm)
        assertEquals(TermStatus.IGNORED, TermPromoter(st).promote(GlossaryEntry(term = "a", seen = 9, status = TermStatus.IGNORED)).status)
    }

    @Test fun requiresToolCapableLlm() = runTest {
        assertFailsWith<IllegalStateException> { KnowledgeAgent(FakeLlm(mutableListOf()), g, st).learn(rec, segs) }
    }
}
