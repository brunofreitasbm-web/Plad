package com.plad.shared.export

import com.plad.shared.model.*
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExportersTest {
    private val rec = Recording(id = 1, startedAt = 1_797_777_000_000, durationMs = 5_280_000)
    private val report = Report(
        titulo = "Proposta <Acme> & Cia", resumo = "Resumo curto",
        tarefas = listOf(Item("Enviar contrato", responsavel = "Ana", prazo = "sexta")),
        analise = Analysis(insights = listOf(Item("Cliente quer piloto", minuto = 12, falante = "Bia")), riscos = listOf(Item("Preço alto"))),
        ata = Minutes(participantes = listOf("Ana", "Bia"), deliberacoes = listOf(Item("Fechar piloto"))),
        mapaMarkdown = "# Mapa\n- Piloto\n  - Prazo\n- Preço",
    )
    private val segs = listOf(Segment(1, "Ana", 65_000, 70_000, "Bom dia"))

    @Test fun docxIsAValidZipWithTitleAndContent() {
        val bytes = DocxWriter().write(rec, report)
        val zip = ZipInputStream(ByteArrayInputStream(bytes))
        val files = generateSequence { zip.nextEntry }.associate { it.name to String(zip.readBytes()) }
        assertEquals(setOf("[Content_Types].xml", "_rels/.rels", "word/document.xml"), files.keys)
        val doc = files.getValue("word/document.xml")
        assertContains(doc, "Proposta &lt;Acme&gt; &amp; Cia")
        assertContains(doc, "Fechar piloto"); assertContains(doc, "<w:document")
        javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(doc.encodeToByteArray()))
    }

    @Test fun htmlPutsAnalysisFirstAndEscapes() {
        val html = reportToHtml(rec, report, includeTranscript = false, segments = segs)
        assertContains(html, "<h1>Proposta &lt;Acme&gt; &amp; Cia</h1>")
        val order = listOf("Análise e conhecimento", "Ata", "Resumo", "Mapa em tópicos").map { html.indexOf(">$it<") }
        assertTrue(order.all { it > 0 } && order == order.sorted(), "$order")
        assertContains(html, "<ul><li>Piloto</li><ul><li>Prazo</li></ul><li>Preço</li></ul>")
        assertFalse("Transcrição" in html); assertFalse("Bom dia" in html)
    }

    @Test fun transcriptOnlyWhenAsked() {
        val html = reportToHtml(rec, report, includeTranscript = true, segments = segs)
        assertContains(html, "Transcrição"); assertContains(html, "<b>Ana</b> (1:05): Bom dia")
        assertContains(MarkdownExporter.export(rec, report), "## Análise e conhecimento")
    }

    @Test fun participantsPdfNeverCarriesInternalAnalysis() {
        val full = Report(
            titulo = "Reunião", resumo = "Resumo ok", tarefas = listOf(Item("TAREFA-OK")),
            analise = Analysis(
                insights = listOf(Item("INSIGHT-SECRETO")), riscos = listOf(Item("RISCO-SECRETO")), pendencias = listOf(Item("PENDENCIA-OK")),
                recomendacoes = listOf(Item("RECOMENDACAO-SECRETA")), chanceFechar = "alta", justificativaChance = "JUSTIFICATIVA-SECRETA",
            ),
            ata = Minutes(deliberacoes = listOf(Item("DELIBERACAO-OK"))), mapaMarkdown = "# Mapa\n- MAPA-SECRETO", etiquetas = listOf("ETIQUETA-SECRETA"),
        )
        val html = reportToHtml(rec, full.forParticipants(), includeTranscript = false, segments = segs)
        listOf("INSIGHT-SECRETO", "RISCO-SECRETO", "RECOMENDACAO-SECRETA", "JUSTIFICATIVA-SECRETA", "MAPA-SECRETO", "ETIQUETA-SECRETA", "Chance de fechar", "Bom dia")
            .forEach { assertFalse(it in html, it) }
        listOf("TAREFA-OK", "PENDENCIA-OK", "DELIBERACAO-OK", "Resumo ok").forEach { assertTrue(it in html, it) }
    }
}
