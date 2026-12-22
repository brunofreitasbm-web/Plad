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

    @Test fun contextStaysTheSameAfterCorrection() = runTest {
        g.upsert(GlossaryEntry(term = "CPL", status = TermStatus.CONFIRMED))
        val llm = FakeToolLlm(listOf(toolUse("corrigir_transcricao", "trecho" to "cê pê éle", "termo" to "CPL"), done))
        val out = KnowledgeAgent(llm, g, st).learn(rec, segs)
        assertTrue("O CPL subiu" in out[0].text)
        assertEquals(2, llm.contexts.size); assertEquals(1, llm.contexts.toSet().size)
    }

    @Test fun learnedVariantIsAppliedInNextRecordingWithoutModel() = runTest {
        g.upsert(GlossaryEntry(term = "CPL", status = TermStatus.CONFIRMED, variants = listOf("cê pê éle")))
        assertTrue("O CPL subiu" in run(s = segs)[0].text)
    }

    private val maria = listOf(Segment(1, "Ana", 0, 1, "A Maria disse que a fila está vazia, mas a IA ia resolver."))

    @Test fun correctionRespectsWordBoundaryAndCase() = runTest {
        g.upsert(GlossaryEntry(term = "IA", status = TermStatus.CONFIRMED))
        val out = run(toolUse("corrigir_transcricao", "trecho" to "ia", "termo" to "IA"), s = maria)
        assertEquals("A Maria disse que a fila está vazia, mas a IA ia resolver.", out[0].text)   // "ia" < 3 letras: recusado
        g.upsert(g.term("IA").copy(term = "Marta", status = TermStatus.CONFIRMED, id = g.term("IA").id))
        val out2 = run(toolUse("corrigir_transcricao", "trecho" to "maria", "termo" to "Marta"), s = maria)
        assertTrue("A Marta disse" in out2[0].text && "vazia" in out2[0].text)
        assertEquals(listOf("maria"), g.term("Marta").variants)
    }

    @Test fun shortVariantIsRefusedAndNeverStored() = runTest {
        g.upsert(GlossaryEntry(term = "IA", status = TermStatus.CONFIRMED))
        run(toolUse("corrigir_transcricao", "trecho" to "ia", "termo" to "IA"), s = maria)
        assertTrue(g.term("IA").variants.isEmpty())
        g.upsert(GlossaryEntry(term = "ZZZ", status = TermStatus.CONFIRMED, variants = listOf("ia")))
        assertTrue("Maria" in run(s = maria)[0].text && "vazia" in run(s = maria)[0].text)   // variante curta antiga também não é aplicada
    }

    @Test fun variantOnlyStoredForConfirmedTerm() = runTest {
        st.set(KnowledgeSettings.onlyConfirmed, false)
        g.upsert(GlossaryEntry(term = "CPL", status = TermStatus.SUGGESTED))
        run(toolUse("corrigir_transcricao", "trecho" to "cê pê éle", "termo" to "CPL"))
        assertTrue(g.term("CPL").variants.isEmpty())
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
        val s = listOf(Segment(1, "Ana", 0, 1, "O SLA é o acordo de nível combinado."))
        propose().learn(rec, s); assertEquals(TermStatus.SUGGESTED, g.term("SLA").status)
        propose().learn(rec.copy(startedAt = 200), s); assertEquals(TermStatus.CONFIRMED, g.term("SLA").status)
    }

    @Test fun definitionNotInConversationNeverAutoConfirms() = runTest {
        st.set(KnowledgeSettings.confirmAfter, 2)
        repeat(3) { n ->
            KnowledgeAgent(FakeToolLlm(listOf(toolUse("propor_termo", "termo" to "SLA", "definicao" to "acordo de nível", "confianca" to "0.9"), done)), g, st).learn(rec.copy(startedAt = n.toLong()), segs)
        }
        assertEquals(TermStatus.SUGGESTED, g.term("SLA").status); assertEquals(1, g.term("SLA").seen)
    }

    @Test fun differentDefinitionRestartsCount() = runTest {
        st.set(KnowledgeSettings.confirmAfter, 2)
        val s = listOf(Segment(1, "Ana", 0, 1, "SLA quer dizer alfa ou beta"))
        KnowledgeAgent(FakeToolLlm(listOf(toolUse("propor_termo", "termo" to "SLA", "definicao" to "alfa", "confianca" to "0.9"), done)), g, st).learn(rec, s)
        KnowledgeAgent(FakeToolLlm(listOf(toolUse("propor_termo", "termo" to "SLA", "definicao" to "beta", "confianca" to "0.9"), done)), g, st).learn(rec, s)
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
