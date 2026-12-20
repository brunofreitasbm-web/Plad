package com.plad.app.backup

import com.plad.shared.model.*
import com.plad.shared.settings.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private class MemRecordings : RecordingRepository {
    val rows = MutableStateFlow<List<Recording>>(emptyList())
    val segs = mutableMapOf<Long, List<Segment>>(); val reports = mutableMapOf<Long, Report>()
    override suspend fun insert(r: Recording): Long { val id = rows.value.size + 1L; rows.value += r.copy(id = id); return id }
    override suspend fun update(r: Recording) { rows.value = rows.value.map { if (it.id == r.id) r else it } }
    override suspend fun delete(id: Long) { rows.value = rows.value.filter { it.id != id } }
    override suspend fun get(id: Long) = rows.value.find { it.id == id }
    override fun observeAll(): Flow<List<Recording>> = rows
    override suspend fun saveSegments(recordingId: Long, segments: List<Segment>) { segs[recordingId] = segments }
    override suspend fun segments(recordingId: Long) = segs[recordingId].orEmpty()
    override suspend fun saveReport(recordingId: Long, report: Report) { reports[recordingId] = report }
    override suspend fun report(recordingId: Long) = reports[recordingId]
    override suspend fun addHighlight(h: Highlight) {}
    override suspend fun highlights(recordingId: Long) = emptyList<Highlight>()
    override suspend fun search(query: String, limit: Int) = emptyList<SearchHit>()
}

private class MemGlossary : GlossaryRepository {
    val items = mutableListOf<GlossaryEntry>()
    override suspend fun find(query: String, limit: Int) = items.filter { it.term == query }
    override suspend fun get(id: Long) = items.find { it.id == id }
    override suspend fun upsert(e: GlossaryEntry): Long { items += e.copy(id = items.size + 1L); return items.size.toLong() }
    override suspend fun byStatus(s: TermStatus) = items.filter { it.status == s }
    override suspend fun forContext(client: String?, area: String?, limit: Int) = items
    override fun observePending(): Flow<List<GlossaryEntry>> = MutableStateFlow(items)
    override suspend fun clear() { items.clear() }
}

class BackupZipTest {
    private val flag = switch("t.flag", true, "Teste", "Flag")
    private val name = text("t.name", "padrão", "Teste", "Nome")
    private val key = text("t.apiKey", "", "Teste", "Chave", secret = true)
    private val all = listOf(flag, name, key)

    @Test fun roundTrip() = runTest {
        val dir = kotlin.io.path.createTempDirectory().toFile()
        val audio = File(dir, "a.m4a").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val rec = MemRecordings(); val gl = MemGlossary(); val st = MemorySettingsStore()
        val a = rec.insert(Recording(title = "Com áudio", startedAt = 10, durationMs = 99, status = Status.READY, audioPath = audio.path, client = "Acme"))
        val b = rec.insert(Recording(title = "Áudio já apagado", startedAt = 20, status = Status.READY, audioPath = "/nao/existe.m4a", audioDeletedAt = 5))
        rec.saveReport(a, Report(titulo = "T", resumo = "R", analise = Analysis(riscos = listOf(Item("risco", minuto = 3)))))
        rec.saveSegments(a, listOf(Segment(a, "Ana", 0, 1000, "olá, \"mundo\"")))
        gl.upsert(GlossaryEntry(term = "CPL", variants = listOf("cê-pê-éle", "c p l"), expansion = "Custo por Lead", definition = "linha 1\nlinha 2, com \"aspas\"", status = TermStatus.CONFIRMED, seen = 4, confidence = 0.9, examples = listOf("ex1")))
        gl.upsert(GlossaryEntry(term = "XYZ"))
        st.set(flag, false); st.set(key, "SEGREDO")

        val out = ByteArrayOutputStream(); BackupZip(rec, gl, st, all).export(out)
        val z = ZipInputStream(ByteArrayInputStream(out.toByteArray()))
        val names = generateSequence { z.nextEntry?.name }.toList()
        assertEquals(listOf("settings.json", "glossary.csv", "recordings/1.json", "recordings/2.json", "audio/1.m4a"), names)
        assertFalse("SEGREDO" in String(ZipInputStream(ByteArrayInputStream(out.toByteArray())).also { it.nextEntry }.readBytes()))

        val rec2 = MemRecordings(); val gl2 = MemGlossary(); val st2 = MemorySettingsStore()
        BackupZip(rec2, gl2, st2, all).import(ByteArrayInputStream(out.toByteArray()), File(dir, "novo"))

        assertEquals(false, st2.get(flag)); assertEquals("padrão", st2.get(name)); assertEquals("", st2.get(key))
        assertEquals(2, gl2.items.size)
        assertEquals(gl.items.map { it.copy(id = 0) }.sortedBy { it.term }, gl2.items.map { it.copy(id = 0) }.sortedBy { it.term })
        val r1 = rec2.get(1)!!
        assertEquals("Com áudio", r1.title); assertEquals("Acme", r1.client); assertEquals(Status.READY, r1.status)
        assertEquals(listOf<Byte>(1, 2, 3, 4), File(assertNotNull(r1.audioPath)).readBytes().toList())
        assertNull(rec2.get(2)!!.audioPath)
        assertEquals(rec.reports[a], rec2.report(1)); assertEquals("olá, \"mundo\"", rec2.segments(1).single().text); assertEquals(1L, rec2.segments(1).single().recordingId)
        assertNull(rec2.report(2)); assertEquals(b, 2L)
    }
}
