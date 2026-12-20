package com.plad.shared.ai

import com.plad.shared.model.*
import com.plad.shared.settings.AnalysisSettings
import com.plad.shared.settings.MemorySettingsStore
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ReportBuilderTest {
    private val rec = Recording(id = 1, title = "Reunião", startedAt = 0)
    private val segs = listOf(Segment(1, "Ana", 0, 5000, "Vamos falar do CPL"))
    private val json = """{"titulo":"Sobre CPL","resumo":"r","analise":{"foco":"vendas","insights":[{"texto":"a","minuto":0,"falante":"Ana"}],"chanceFechar":"alta"},"etiquetas":["x"]}"""

    @Test fun cleanJson() = runTest {
        val llm = FakeLlm(mutableListOf(json))
        val r = ReportBuilder(llm, MemorySettingsStore()).build(rec, segs, emptyList())
        assertEquals("Sobre CPL", r.titulo); assertEquals(1, r.analise.insights.size); assertEquals("alta", r.analise.chanceFechar)
        assertTrue("Vamos falar do CPL" in llm.calls[0].third!!)
    }

    @Test fun fencedJsonWithSurroundingText() = runTest {
        val llm = FakeLlm(mutableListOf("Claro! Aqui está:\n```json\n$json\n```\nQualquer coisa me diga."))
        assertEquals("Sobre CPL", ReportBuilder(llm, MemorySettingsStore()).build(rec, segs, emptyList()).titulo)
    }

    @Test fun invalidJsonRetriesOnceThenThrows() = runTest {
        val llm = FakeLlm(mutableListOf("nada", "{quebrado"))
        assertFailsWith<ReportParseException> { ReportBuilder(llm, MemorySettingsStore()).build(rec, segs, emptyList()) }
        assertEquals(2, llm.calls.size)
    }

    @Test fun secondAttemptCanSucceed() = runTest {
        val llm = FakeLlm(mutableListOf("nada", json))
        assertEquals("Sobre CPL", ReportBuilder(llm, MemorySettingsStore()).build(rec, segs, emptyList()).titulo)
    }

    @Test fun emptyTranscriptDoesNotCallClaude() = runTest {
        val llm = FakeLlm(mutableListOf())
        val r = ReportBuilder(llm, MemorySettingsStore()).build(rec, listOf(Segment(1, "A", 0, 1, "  ...")), emptyList())
        assertEquals(0, llm.calls.size); assertTrue("fala" in r.resumo)
    }

    @Test fun settingsShapeTheResult() = runTest {
        val s = MemorySettingsStore().apply { set(AnalysisSettings.blockInsights, false); set(AnalysisSettings.mindmap, false) }
        val r = ReportBuilder(FakeLlm(mutableListOf(json)), s).build(rec, segs, emptyList())
        assertTrue(r.analise.insights.isEmpty())
    }

    @Test fun glossaryGoesIntoPromptOnlyConfirmed() = runTest {
        val llm = FakeLlm(mutableListOf(json))
        val g = listOf(GlossaryEntry(term = "CPL", expansion = "custo por lead", status = TermStatus.CONFIRMED), GlossaryEntry(term = "XYZ", status = TermStatus.SUGGESTED))
        ReportBuilder(llm, MemorySettingsStore()).build(rec, segs, g)
        assertTrue("CPL = custo por lead" in llm.calls[0].second); assertFalse("XYZ" in llm.calls[0].second)
    }

    @Test fun ninetyMinutesBuildsPrompt() = runTest {
        val long = (0 until 540).map { Segment(1, "Ana", it * 10_000L, it * 10_000L + 9_000, "Frase longa da reunião número $it " + "palavra ".repeat(25)) }
        val llm = FakeLlm(mutableListOf(json))
        ReportBuilder(llm, MemorySettingsStore()).build(rec, long, emptyList())
        val ctx = llm.calls[0].third!!
        assertTrue(ctx.length > 100_000); assertTrue("[89:50]" in ctx)
        assertEquals(1, llm.calls.size)
    }

    @Test fun userChosenSalesKeepsChanceEvenIfClaudeSaysGeneric() = runTest {
        val j = json.replace("\"foco\":\"vendas\"", "\"foco\":\"generico\"")
        val r = ReportBuilder(FakeLlm(mutableListOf(j)), MemorySettingsStore()).build(rec.copy(focus = Focus.SALES), segs, emptyList())
        assertEquals("alta", r.analise.chanceFechar)
        val t = ReportBuilder(FakeLlm(mutableListOf(json)), MemorySettingsStore()).build(rec.copy(focus = Focus.TEAM), segs, emptyList())
        assertNull(t.analise.chanceFechar)
        val a = ReportBuilder(FakeLlm(mutableListOf(j)), MemorySettingsStore()).build(rec, segs, emptyList())   // AUTO: vale o Claude
        assertNull(a.analise.chanceFechar)
    }

    @Test fun withoutSpeakersPromptsInferenceAndShowsHonestNote() = runTest {
        val voz = listOf(Segment(1, "Voz", 0, 5000, "Vamos falar do CPL"))
        val llm = FakeLlm(mutableListOf(json))
        val r = ReportBuilder(llm, MemorySettingsStore()).build(rec, voz, emptyList())
        assertTrue("SEM inventar nomes" in llm.calls[0].second)
        assertEquals(listOf(ReportPrompts.NO_SPEAKER_NOTE), r.ata.participantes)
        assertNull(r.analise.insights[0].falante)
        val normal = FakeLlm(mutableListOf(json))
        ReportBuilder(normal, MemorySettingsStore()).build(rec, segs, emptyList())
        assertFalse("SEM inventar nomes" in normal.calls[0].second)
    }
}
