package com.plad.app.data

import androidx.room.Room
import org.robolectric.RuntimeEnvironment
import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.Recording
import com.plad.shared.model.Report
import com.plad.shared.model.Segment
import com.plad.shared.model.Status
import com.plad.shared.model.TermStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class RoomRepositoriesTest {
    private lateinit var db: PladDatabase
    private lateinit var rec: RoomRecordingRepository
    private lateinit var gl: RoomGlossaryRepository

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), PladDatabase::class.java).allowMainThreadQueries().build()
        rec = RoomRecordingRepository(db); gl = RoomGlossaryRepository(db)
    }
    @After fun close() = db.close()

    @Test fun searchFindsSegmentIgnoringAccentAndCase() = runBlocking {
        val id = rec.insert(Recording(startedAt = 1))
        rec.saveSegments(id, listOf(Segment(0, "Falante A", 1000, 2000, "Vamos revisar a PROPOSTA comercial"), Segment(0, "Falante B", 3000, 4000, "Ok, está ótimo")))
        assertEquals(listOf(1000L), rec.search("proposta").map { it.startMs })
        assertEquals(listOf(3000L), rec.search("otimo").map { it.startMs })
        assertEquals(id, rec.search("comerc").single().recordingId)
        // regravar os segmentos troca os antigos e mantém o índice coerente
        rec.saveSegments(id, listOf(Segment(0, "Falante A", 0, 1, "outro assunto")))
        assertTrue(rec.search("proposta").isEmpty()); assertEquals(1, rec.search("assunto").size)
        assertTrue(rec.search("???").isEmpty())
    }

    @Test fun editingASegmentKeepsSearchCoherent() = runBlocking {
        val id = rec.insert(Recording(startedAt = 1, source = "import-text"))
        val a = Segment(0, "Ana", 1000, 2000, "falamos da propsta nova")
        rec.saveSegments(id, listOf(a, Segment(0, "Beto", 3000, 4000, "combinado")))
        assertTrue(rec.search("proposta").isEmpty())
        assertTrue(com.plad.shared.model.TranscriptEdit.save(rec, id, a.copy(recordingId = id), "falamos da proposta nova"))
        val hit = rec.search("proposta").single()
        assertEquals(1000L, hit.startMs)
        assertTrue(rec.search("propsta").isEmpty())
        assertEquals(listOf("Ana", "Beto"), rec.segments(id).map { it.speaker })
        assertEquals(listOf(1000L, 3000L), rec.segments(id).map { it.startMs })
    }

    @Test fun recordingReportAndHighlightRoundTrip() = runBlocking {
        val id = rec.insert(Recording(startedAt = 5, title = "Reunião"))
        rec.update(rec.get(id)!!.copy(status = Status.READY, readyAt = 9, keepAudio = true))
        assertEquals(Status.READY, rec.get(id)!!.status)
        rec.saveReport(id, Report(titulo = "T", resumo = "R"))
        assertEquals("T", rec.report(id)!!.titulo)
        rec.addHighlight(com.plad.shared.model.Highlight(id, 700, "importante"))
        assertEquals(700L, rec.highlights(id).single().atMs)
    }

    @Test fun glossaryFindsByVariantAndStaysInSyncOnUpdate() = runBlocking {
        val id = gl.upsert(GlossaryEntry(term = "CPL", variants = listOf("cê pê éle"), expansion = "Custo por Lead"))
        assertEquals("CPL", gl.find("cê pê éle").single().term)
        assertEquals("CPL", gl.find("CE PE ELE").single().term)
        assertEquals("CPL", gl.find("custo por lead").single().term)
        gl.upsert(gl.get(id)!!.copy(variants = listOf("cepeéle")))
        assertTrue(gl.find("cê pê éle").isEmpty()); assertEquals("CPL", gl.find("cepeele").single().term)
    }

    @Test fun exactTermSurvivesManyTermsWithSamePrefix() = runBlocking {
        repeat(15) { gl.upsert(GlossaryEntry(term = "CPL$it", seen = 100)) }
        gl.upsert(GlossaryEntry(term = "CPL", seen = 1))
        assertEquals("CPL", gl.find("cpl", 10).first().term)
    }

    @Test fun upsertOfExistingTermUpdatesInsteadOfDuplicating() = runBlocking {
        val a = gl.upsert(GlossaryEntry(term = "CPL", seen = 1))
        val b = gl.upsert(GlossaryEntry(term = " cpl", seen = 5))
        assertEquals(a, b); assertEquals(5, gl.get(a)!!.seen); assertEquals(1, gl.byStatus(TermStatus.SUGGESTED).size)
    }

    @Test fun forContextOnlyConfirmedPrioritisingClientAreaAndSeen() = runBlocking {
        gl.upsert(GlossaryEntry(term = "A-geral", status = TermStatus.CONFIRMED, seen = 50))
        gl.upsert(GlossaryEntry(term = "B-area", status = TermStatus.CONFIRMED, area = "vendas", seen = 2))
        gl.upsert(GlossaryEntry(term = "C-cliente", status = TermStatus.CONFIRMED, client = "Acme", seen = 1))
        gl.upsert(GlossaryEntry(term = "D-sugerido", status = TermStatus.SUGGESTED, client = "Acme", seen = 99))
        gl.upsert(GlossaryEntry(term = "E-ignorado", status = TermStatus.IGNORED, seen = 99))
        assertEquals(listOf("C-cliente", "B-area", "A-geral"), gl.forContext("Acme", "vendas", 10).map { it.term })
        assertEquals(listOf("A-geral", "B-area", "C-cliente"), gl.forContext(null, null, 10).map { it.term })
        assertEquals(1, gl.forContext(null, null, 1).size)
        assertEquals(listOf("D-sugerido"), gl.byStatus(TermStatus.SUGGESTED).map { it.term })
    }

    @Test fun flagsAndSpeakerNamesRoundTrip() = runBlocking {
        val id = rec.insert(Recording(startedAt = 1))
        rec.update(rec.get(id)!!.copy(pinned = true, starred = true, speakerNames = mapOf("Falante A" to "Bruno")))
        val r = rec.get(id)!!
        assertTrue(r.pinned && r.starred && !r.archived)
        assertEquals(mapOf("Falante A" to "Bruno"), r.speakerNames)
    }

    @Test fun deleteRemovesEverythingOfOneRecordingOnly() = runBlocking {
        val a = rec.insert(Recording(startedAt = 1)); val b = rec.insert(Recording(startedAt = 2))
        for (id in listOf(a, b)) {
            rec.saveSegments(id, listOf(Segment(0, "Falante A", 0, 1, "assunto secreto")))
            rec.saveReport(id, Report(titulo = "T$id", resumo = "r")); rec.addHighlight(com.plad.shared.model.Highlight(id, 5, "x"))
        }
        rec.delete(a)
        assertEquals(null, rec.get(a)); assertTrue(rec.segments(a).isEmpty()); assertEquals(null, rec.report(a)); assertTrue(rec.highlights(a).isEmpty())
        assertEquals(listOf(b), rec.search("secreto").map { it.recordingId })
        assertEquals("T$b", rec.report(b)!!.titulo)
    }

    /** A atualização por cima da versão instalada não pode apagar as gravações. */
    @Test fun migration2To3KeepsRecordings() = runBlocking {
        val ctx = RuntimeEnvironment.getApplication(); ctx.deleteDatabase("mig.db")
        val first = Room.databaseBuilder(ctx, PladDatabase::class.java, "mig.db").allowMainThreadQueries().build()
        RoomRecordingRepository(first).insert(Recording(startedAt = 7, title = "antiga"))
        // volta o arquivo ao formato da versão 2: sem as quatro colunas novas
        first.openHelper.writableDatabase.let { d ->
            for (c in listOf("pinned", "archived", "starred", "speakerNames")) d.execSQL("ALTER TABLE RecordingEntity DROP COLUMN $c")
            d.version = 2
        }
        first.close()
        val db2 = Room.databaseBuilder(ctx, PladDatabase::class.java, "mig.db").addMigrations(PladDatabase.MIGRATION_2_3).allowMainThreadQueries().build()
        val r = RoomRecordingRepository(db2).get(1)!!
        assertEquals("antiga", r.title); assertTrue(!r.pinned && !r.archived && !r.starred && r.speakerNames.isEmpty())
        db2.close()
    }
}
