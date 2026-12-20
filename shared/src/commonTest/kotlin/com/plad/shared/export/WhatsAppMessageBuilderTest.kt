package com.plad.shared.export

import com.plad.shared.model.*
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val rec = Recording(id = 1, startedAt = 1_797_777_000_000, durationMs = 88 * 60_000L)   // 2026-12-20 14:30 UTC
private val report = Report(
    titulo = "Proposta Acme", resumo = "RESUMO",
    tarefas = listOf(Item("Mandar contrato"), Item("Agendar revisão")),
    analise = Analysis(
        insights = listOf(Item("INSIGHT-X1")),
        riscos = listOf(Item("RISCO-X2 cliente reclama do preço")),
        pendencias = listOf(Item("Definir data de início")),
        recomendacoes = listOf(Item("RECOMENDACAO-X3 falar de desconto")),
        chanceFechar = "CHANCE-X4", justificativaChance = "JUSTIFICATIVA-X5",
    ),
    ata = Minutes(
        deliberacoes = listOf(Item("Fechar o piloto")),
        encaminhamentos = listOf(Item("Mandar contrato", responsavel = "Ana", prazo = "sexta")),
    ),
)
private val secrets = listOf("INSIGHT-X1", "RISCO-X2", "RECOMENDACAO-X3", "CHANCE-X4", "JUSTIFICATIVA-X5")

class WhatsAppMessageBuilderTest {
    private fun msg(internal: Boolean, r: Report = report, risks: Boolean = true) =
        WhatsAppMessageBuilder.build(rec, r, internal, header = "", footer = "_Resumo gerado pelo Plad_", emojis = true, includeRisks = risks)

    @Test fun participantsNeverGetInternalAnalysis() {
        val m = msg(internal = false)
        assertContains(m, "*Deliberações*"); assertContains(m, "*Encaminhamentos*")
        secrets.forEach { assertFalse(it in m, "vazou: $it") }
    }

    @Test fun format() {
        val m = msg(internal = false)
        assertContains(m, "*Reunião – Proposta Acme*")
        assertContains(m, "• Fechar o piloto")
        assertContains(m, "• Mandar contrato — *Ana* até sexta")
        assertContains(m, "• Agendar revisão")                 // próximos passos, sem repetir o que já é encaminhamento
        assertEquals(1, Regex("Mandar contrato").findAll(m).count())
        assertContains(m, "1h28")
        assertTrue(m.endsWith("_Resumo gerado pelo Plad_"))
        assertEquals("20/12/2026 · 14h30", dateTime(rec.startedAt, TimeZone.UTC))
    }

    @Test fun internalAddsInsightsRisksAndAdvice() {
        val m = msg(internal = true)
        secrets.forEach { assertContains(m, it) }
        val semRiscos = msg(internal = true, risks = false)
        assertContains(semRiscos, "INSIGHT-X1"); assertFalse("RISCO-X2" in semRiscos)
    }

    @Test fun emptyBlocksAreOmitted() {
        val m = msg(internal = true, r = Report(titulo = "Vazio", resumo = ""))
        listOf("Deliberações", "Encaminhamentos", "Pendências", "Próximos passos", "Riscos", "insights").forEach { assertFalse(it in m, it) }
        assertContains(m, "*Reunião – Vazio*")
    }

    @Test fun headerAndNoEmoji() {
        val m = WhatsAppMessageBuilder.build(rec, report, false, "Olá, time!", "", emojis = false)
        assertTrue(m.startsWith("Olá, time!")); assertFalse("📅" in m)
    }
}
