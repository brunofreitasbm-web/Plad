package com.plad.shared.model

import com.plad.shared.ai.ChatService
import com.plad.shared.ai.FakeLlm
import com.plad.shared.ai.FakeRecordings
import com.plad.shared.export.MarkdownExporter
import com.plad.shared.export.WhatsAppMessageBuilder
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class SpeakerNamesTest {
    private val names = mapOf("Falante A" to "Bruno", "Falante B" to "Marta")

    @Test fun wordBoundaryAndSimultaneousSwap() {
        assertEquals("Bruno falou com Marta", SpeakerNames.apply("Falante A falou com Falante B", names))
        assertEquals("Falante AB e Bruno.", SpeakerNames.apply("Falante AB e Falante A.", names))
        assertEquals("Falante B disse que Falante A ouviu", SpeakerNames.apply("Falante A disse que Falante B ouviu", mapOf("Falante A" to "Falante B", "Falante B" to "Falante A")))
    }

    @Test fun segmentsGetNamesInSpeakerAndText() {
        val s = Segment(1, "Falante A", 0, 1, "Falante B, concorda?").withNames(names)
        assertEquals("Bruno", s.speaker); assertEquals("Marta, concorda?", s.text)
    }

    @Test fun blankNameKeepsOriginal() {
        assertEquals("Falante A e Marta", SpeakerNames.apply("Falante A e Falante B", mapOf("Falante A" to "  ", "Falante B" to "Marta")))
    }

    @Test fun twoSpeakersWithSameNameShowAsOne() {
        val r = Report("t", "r", ata = Minutes(participantes = listOf("Falante A", "Falante B", "Ana")))
        assertEquals(listOf("Bia", "Ana"), r.withNames(mapOf("Falante A" to "Bia", "Falante B" to "Bia")).ata.participantes)
    }

    @Test fun reportCoversItemsMinutesAndFreeTexts() {
        val r = Report(
            titulo = "Com Falante A", resumo = "RESUMO Falante A pediu",
            tarefas = listOf(Item("t", falante = "Falante B", responsavel = "Falante A")),
            analise = Analysis(insights = listOf(Item("Falante B sugeriu", falante = "Falante B")), justificativaChance = "Falante A topou"),
            ata = Minutes(participantes = listOf("Falante A"), deliberacoes = listOf(Item("Falante A decidiu", responsavel = "Falante B"))),
        )
        val n = r.withNames(names)
        assertEquals("Bruno", n.tarefas[0].responsavel); assertEquals("Marta", n.tarefas[0].falante)
        assertEquals("Marta sugeriu", n.analise.insights[0].texto); assertEquals("Marta", n.analise.insights[0].falante)
        assertEquals("Bruno topou", n.analise.justificativaChance); assertEquals("RESUMO Bruno pediu", n.resumo)
        assertEquals(listOf("Bruno"), n.ata.participantes); assertEquals("Marta", n.ata.deliberacoes[0].responsavel)
    }

    @Test fun speakersListHasTimeAndSampleAndIgnoresVoz() {
        val segs = listOf(
            Segment(1, "Falante A", 0, 120_000, "Oi, tudo bem com vocês hoje? Vamos começar."),
            Segment(1, "Falante B", 120_000, 150_000, "Sim."),
            Segment(1, "Falante A", 150_000, 210_000, "Segue o assunto."),
            Segment(1, "Voz", 0, 5, "x"),
        )
        val s = SpeakerNames.speakers(segs, mapOf("Falante A" to "Bruno"))
        assertEquals(listOf("Falante A", "Falante B"), s.map { it.label })
        assertEquals("Bruno", s[0].name); assertEquals("Falante B", s[1].name)
        assertEquals(180_000, s[0].speakMs); assertTrue(s[0].sample.startsWith("Oi, tudo bem"))
        assertEquals("3 min", SpeakerNames.speakTime(180_000)); assertEquals("30 s", SpeakerNames.speakTime(30_000))
    }

    @Test fun cardOnlyWithTwoDistinctSpeakersNotVoz() {
        val voz = List(5) { Segment(1, "Voz", 0, 1000, "texto") }
        assertFalse(SpeakerNames.canName(voz))
        assertFalse(SpeakerNames.canName(listOf(Segment(1, "Falante A", 0, 1, "a"), Segment(1, "Falante A", 1, 2, "b"))))
        assertTrue(SpeakerNames.canName(listOf(Segment(1, "Falante A", 0, 1, "a"), Segment(1, "Falante B", 1, 2, "b"))))
    }

    @Test fun askOnlyWhenFreshTwoSpeakersNoNamesAndEnabled() {
        val segs = listOf(Segment(1, "Falante A", 0, 1, "a"), Segment(1, "Falante B", 1, 2, "b"))
        val rec = Recording(1, "x", 0, status = Status.READY, readyAt = 1000)
        assertTrue(SpeakerNames.shouldAsk(rec, segs, true, 2000))
        assertFalse(SpeakerNames.shouldAsk(rec, segs, false, 2000))
        assertFalse(SpeakerNames.shouldAsk(rec.copy(speakerNames = mapOf("Falante A" to "B")), segs, true, 2000))
        assertFalse(SpeakerNames.shouldAsk(rec, segs, true, 1000 + 25 * 3_600_000L))
    }

    private val rec = Recording(1, "Reunião", 1_797_777_000_000, 60_000, speakerNames = mapOf("Falante A" to "NOME-UNICO-ZETA"))
    private val rep = Report("T", "R", ata = Minutes(deliberacoes = listOf(Item("Falante A aprovou", responsavel = "Falante A"))),
        analise = Analysis(riscos = listOf(Item("RISCO-INTERNO Falante A"))))

    @Test fun markdownUsesNamesInReportAndTranscript() {
        val md = MarkdownExporter.export(rec, rep, true, listOf(Segment(1, "Falante A", 0, 1, "oi")))
        assertContains(md, "NOME-UNICO-ZETA aprovou"); assertContains(md, "**NOME-UNICO-ZETA** (0:00): oi"); assertFalse("Falante A" in md)
    }

    @Test fun whatsAppUsesNamesAndParticipantsStillHideRisks() {
        val part = WhatsAppMessageBuilder.build(rec, rep, false, "", "", false)
        assertContains(part, "NOME-UNICO-ZETA aprovou"); assertFalse("RISCO-INTERNO" in part)
        assertContains(WhatsAppMessageBuilder.build(rec, rep, true, "", "", false), "RISCO-INTERNO NOME-UNICO-ZETA")
    }

    @Test fun chatPromptUsesNames() = runTest {
        val repo = FakeRecordings().apply { recs[1] = rec; segs[1] = listOf(Segment(1, "Falante A", 61_000, 70_000, "preço é 10 mil")) }
        val llm = FakeLlm(mutableListOf("ok"))
        ChatService(llm, repo).ask("quem falou?", 1)
        val ctx = llm.calls[0].third!!
        assertContains(ctx, "NOME-UNICO-ZETA: preço é 10 mil"); assertFalse("Falante A" in ctx)
    }

    @Test fun driveRequeuedOnlyWhenRecordingHasDriveDoc() = runTest {
        val repo = FakeRecordings().apply { recs[1] = rec.copy(driveDocId = "doc1"); recs[2] = rec.copy(id = 2, driveDocId = null) }
        val queued = mutableListOf<Long>()
        SpeakerNames.save(repo, 1, mapOf("Falante A" to "  Ana  ", "Falante B" to " ")) { queued += it }
        SpeakerNames.save(repo, 2, mapOf("Falante A" to "Ana")) { queued += it }
        assertEquals(listOf(1L), queued)
        assertEquals(mapOf("Falante A" to "Ana"), repo.recs[1]!!.speakerNames)
        assertEquals("doc1", repo.recs[1]!!.driveDocId)
    }
}
