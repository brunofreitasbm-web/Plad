package com.plad.app

import android.net.Uri
import androidx.room.Room
import com.plad.app.data.PladDatabase
import com.plad.app.data.RoomGlossaryRepository
import com.plad.app.data.RoomRecordingRepository
import com.plad.app.importer.AudioImporter
import com.plad.app.work.cleanup
import com.plad.app.work.transcribe
import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.Recording
import com.plad.shared.model.Segment
import com.plad.shared.model.Status
import com.plad.shared.model.TermStatus
import com.plad.shared.model.Transcriber
import com.plad.shared.model.TranscriptResult
import com.plad.shared.net.TranscriptionException
import com.plad.shared.settings.MemorySettingsStore
import com.plad.shared.settings.PrivacySettings
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class WorkLogicTest {
    private lateinit var db: PladDatabase
    private lateinit var rec: RoomRecordingRepository
    private lateinit var gl: RoomGlossaryRepository
    private val settings = MemorySettingsStore()
    private val dir = File(RuntimeEnvironment.getApplication().cacheDir, "worklogic").apply { deleteRecursively(); mkdirs() }

    private class Fake(val fail: Exception? = null) : Transcriber {
        var vocab: List<String>? = null; var deleted: String? = null
        override suspend fun transcribe(audio: ByteArray, vocabulary: List<String>, maxSpeakers: Int?): TranscriptResult {
            vocab = vocabulary; fail?.let { throw it }
            return TranscriptResult("r1", listOf(Segment(0, "Falante A", 0, 10, "oi")))
        }
        override suspend fun deleteRemote(remoteId: String) { deleted = remoteId }
    }

    /** Conta envios; await devolve null nas primeiras [pending] consultas. */
    private class Resumable(var pending: Int = 0) : com.plad.shared.net.ResumableTranscriber {
        var starts = 0; var awaits = 0; var lang: String? = null; var labels: Boolean? = null
        override suspend fun transcribe(audio: ByteArray, vocabulary: List<String>, maxSpeakers: Int?) = error("não usado")
        override suspend fun start(audio: ByteArray, vocabulary: List<String>, maxSpeakers: Int?, language: String, speakerLabels: Boolean): String {
            starts++; lang = language; labels = speakerLabels; return "r7"
        }
        override suspend fun await(remoteId: String, budgetMs: Long): TranscriptResult? {
            awaits++; return if (pending-- > 0) null else TranscriptResult(remoteId, listOf(Segment(0, "Falante A", 0, 10, "oi")))
        }
        override suspend fun deleteRemote(remoteId: String) {}
    }

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), PladDatabase::class.java).allowMainThreadQueries().build()
        rec = RoomRecordingRepository(db); gl = RoomGlossaryRepository(db)
    }
    @After fun close() = db.close()

    private suspend fun newRec(): Pair<Long, File> {
        val f = File(dir, "a.m4a").apply { writeBytes(ByteArray(10)) }
        return rec.insert(Recording(startedAt = 1, audioPath = f.path, client = "Acme")) to f
    }

    @Test fun transcribeSavesSegmentsMovesToLearningDeletesRemoteAndSendsConfirmedVocabulary() = runBlocking {
        val (id, f) = newRec()
        gl.upsert(GlossaryEntry(term = "CPL", variants = listOf("cê pê éle"), status = TermStatus.CONFIRMED))
        gl.upsert(GlossaryEntry(term = "XYZ", status = TermStatus.SUGGESTED))
        val t = Fake()
        transcribe(id, rec, gl, settings, t)
        val r = rec.get(id)!!
        assertEquals(Status.LEARNING, r.status); assertEquals("r1", r.remoteTranscriptId); assertNull(r.error)
        assertEquals(1, rec.segments(id).size); assertEquals(id, rec.segments(id)[0].recordingId)
        assertEquals("r1", t.deleted); assertEquals(listOf("CPL", "cê pê éle"), t.vocab)
        assertTrue(f.exists())
    }

    @Test fun resumeAfterInterruptionOnlyPollsAndNeverUploadsAgain() = runBlocking {
        val (id, _) = newRec()
        val t = Resumable(pending = 1)
        assertFalse(transcribe(id, rec, gl, settings, t))           // 1ª execução: criou e ainda processa
        assertEquals("r7", rec.get(id)!!.remoteTranscriptId); assertEquals(Status.TRANSCRIBING, rec.get(id)!!.status)
        assertTrue(transcribe(id, rec, gl, settings, t))            // 2ª execução (retomada): só consulta
        assertEquals(1, t.starts); assertEquals(2, t.awaits)
        assertEquals(Status.LEARNING, rec.get(id)!!.status); assertEquals(1, rec.segments(id).size)
    }

    @Test fun deepSeekTranscribesFromFileWithoutRemoteIdAndClearsProgress() = runBlocking {
        val (id, f) = newRec()
        val http = io.ktor.client.HttpClient(io.ktor.client.engine.mock.MockEngine {
            respond(io.ktor.utils.io.ByteReadChannel("""{"text":"ola"}"""), io.ktor.http.HttpStatusCode.OK, io.ktor.http.headersOf(io.ktor.http.HttpHeaders.ContentType, "application/json"))
        })
        val chunker = object : com.plad.shared.net.AudioChunker {
            override fun durationMs(path: String) = 150_000L
            override fun chunk(path: String, startMs: Long, lengthMs: Long) = ByteArray(4)
        }
        val t = com.plad.shared.net.DeepSeekTranscriber(http, { "k" }, chunker, { 100 })
        assertTrue(transcribe(id, rec, gl, settings, t))
        val r = rec.get(id)!!
        assertEquals(Status.LEARNING, r.status); assertNull(r.remoteTranscriptId)
        assertEquals(listOf("Voz", "Voz"), rec.segments(id).map { it.speaker })
        assertFalse(File(f.parentFile, "asr-progress-$id.json").exists())
    }

    @Test fun resumeWorksEvenIfAudioIsGone() = runBlocking {
        val id = rec.insert(Recording(startedAt = 1, status = Status.TRANSCRIBING, remoteTranscriptId = "r7", audioPath = File(dir, "sumiu.m4a").path))
        val t = Resumable(); assertTrue(transcribe(id, rec, gl, settings, t)); assertEquals(0, t.starts)
    }

    @Test fun languageAndSpeakerLabelsComeFromSettings() = runBlocking {
        val (id, _) = newRec()
        settings.set(com.plad.shared.settings.ConnectionSettings.language, "es"); settings.set(com.plad.shared.settings.ConnectionSettings.speakerLabels, false)
        val t = Resumable(); transcribe(id, rec, gl, settings, t); assertEquals("es", t.lang); assertEquals(false, t.labels)
    }

    @Test fun keepsRemoteWhenSettingOff() = runBlocking {
        val (id, _) = newRec(); settings.set(PrivacySettings.deleteRemote, false)
        val t = Fake(); transcribe(id, rec, gl, settings, t); assertNull(t.deleted)
    }

    @Test fun failureKeepsAudioAndPropagates() = runBlocking {
        val (id, f) = newRec()
        assertFailsWith<TranscriptionException> { transcribe(id, rec, gl, settings, Fake(TranscriptionException("sem chave", false))) }
        assertTrue(f.exists()); assertEquals(Status.UPLOADING, rec.get(id)!!.status)
    }

    @Test fun missingAudioIsPermanentError() = runBlocking {
        val id = rec.insert(Recording(startedAt = 1, audioPath = File(dir, "nao-existe.m4a").path))
        val e = assertFailsWith<TranscriptionException> { transcribe(id, rec, gl, settings, Fake()) }
        assertFalse(e.retryable)
    }

    @Test fun cleanupDeletesOnlyReadyExpiredAndBlocks() = runBlocking {
        val ready = File(dir, "r1.m4a").apply { writeText("x") }; val block = File(dir, "r1_part2.m4a").apply { writeText("x") }
        val other = File(dir, "r10.m4a").apply { writeText("x") }
        val notReady = File(dir, "n.m4a").apply { writeText("x") }
        val a = rec.insert(Recording(startedAt = 1, status = Status.READY, readyAt = 0, audioPath = ready.path))
        val b = rec.insert(Recording(startedAt = 1, status = Status.ANALYZING, readyAt = 0, audioPath = notReady.path))
        rec.insert(Recording(startedAt = 1, status = Status.READY, readyAt = 0, audioPath = other.path, keepAudio = true))
        cleanup(rec, settings, now = 49 * 3_600_000L)
        assertFalse(ready.exists()); assertFalse(block.exists()); assertTrue(other.exists()); assertTrue(notReady.exists())
        assertNotNull(rec.get(a)!!.audioDeletedAt); assertNull(rec.get(a)!!.audioPath); assertNull(rec.get(b)!!.audioDeletedAt)
    }

    @Test fun finishAnalysisKeepsEditsMadeMeanwhile() = runBlocking {
        val id = rec.insert(Recording(startedAt = 1, title = "", status = Status.ANALYZING))
        val stale = rec.get(id)!!
        rec.update(stale.copy(client = "Acme", focus = com.plad.shared.model.Focus.SALES))      // usuário mudou durante a análise
        com.plad.app.work.finishAnalysis(rec, stale, "Reunião X")
        val r = rec.get(id)!!
        assertEquals("Acme", r.client); assertEquals(com.plad.shared.model.Focus.SALES, r.focus)
        assertEquals("Reunião X", r.title); assertEquals(Status.READY, r.status)
        rec.update(r.copy(title = "Meu nome")); com.plad.app.work.finishAnalysis(rec, r.copy(title = "Reunião X"), "Outro")
        assertEquals("Meu nome", rec.get(id)!!.title)
    }

    @Test fun autoAnalysisOffLeavesReadyWithoutReport() = runBlocking {
        assertTrue(com.plad.app.work.shouldAnalyze(settings, false))                                   // padrão: ligado
        settings.set(com.plad.shared.settings.AnalysisSettings.autoAnalyze, false)
        assertFalse(com.plad.app.work.shouldAnalyze(settings, false)); assertTrue(com.plad.app.work.shouldAnalyze(settings, true))   // manual ignora o ajuste
        val id = rec.insert(Recording(startedAt = 1, title = "Minha", status = Status.ANALYZING))
        com.plad.app.work.finishWithoutReport(rec, rec.get(id)!!)
        val r = rec.get(id)!!; assertEquals(Status.READY, r.status); assertEquals("Minha", r.title); assertNull(rec.report(id))
    }

    @Test fun markAudioDeletedKeepsEditsMadeMeanwhile() = runBlocking {
        val id = rec.insert(Recording(startedAt = 1, audioPath = "x", status = Status.READY))
        rec.update(rec.get(id)!!.copy(title = "Novo", client = "Acme"))
        com.plad.app.work.markAudioDeleted(rec, id, 9)
        val r = rec.get(id)!!; assertEquals("Novo", r.title); assertEquals("Acme", r.client); assertNull(r.audioPath); assertEquals(9L, r.audioDeletedAt)
    }

    @Test fun cleanupKeepsTranscriptUntilDriveDelivered() = runBlocking {
        settings.set(PrivacySettings.keepTranscript, false)
        val a = rec.insert(Recording(startedAt = 1, status = Status.READY, readyAt = 0, keepAudio = true))
        val b = rec.insert(Recording(startedAt = 1, status = Status.READY, readyAt = 0, keepAudio = true, driveDocId = "d"))
        settings.set(com.plad.shared.settings.ConnectionSettings.driveTranscript, true)
        for (i in listOf(a, b)) rec.saveSegments(i, listOf(Segment(0, "A", 0, 1, "oi")))
        cleanup(rec, settings, now = 1)
        assertEquals(1, rec.segments(a).size); assertEquals(0, rec.segments(b).size)
    }

    @Test fun retryOnlyForTransientErrorsUnderTheLimit() {
        val tr = com.plad.shared.ai.ClaudeException(429, "429", retryable = true)
        assertTrue(com.plad.app.work.shouldRetry(tr, 0)); assertTrue(com.plad.app.work.shouldRetry(java.io.IOException(), 3))
        assertFalse(com.plad.app.work.shouldRetry(tr, 4)); assertFalse(com.plad.app.work.shouldRetry(IllegalStateException(), 0))
        assertFalse(com.plad.app.work.shouldRetry(com.plad.shared.ai.ClaudeException(401, "401", retryable = false), 0))
    }

    @Test fun importCopiesFileAndCreatesRecording() = runBlocking {
        AppGraph.recordings = rec
        val src = File(dir, "reuniao.mp3").apply { writeBytes(ByteArray(5) { 1 }) }
        var queued = -1L
        val id = AudioImporter.import(RuntimeEnvironment.getApplication(), Uri.fromFile(src)) { queued = it }
        val r = rec.get(id)!!
        assertEquals("import", r.source); assertEquals(Status.RECORDED, r.status); assertEquals("reuniao", r.title); assertEquals(id, queued)
        assertEquals(5, File(r.audioPath!!).length()); assertTrue(r.audioPath!!.endsWith(".mp3"))
    }

    @Test fun textImportCreatesRecordingWithoutAudioAndQueuesOnlyLaterSteps() = runBlocking {
        var queued = -1L
        val id = com.plad.app.importer.TextImporter.import("[00:00:05] Ana: Bom dia, vamos começar.\n[00:00:20] Beto: Bom dia!", "Reunião do Wispr", rec, settings, now = 42) { queued = it }
        val r = rec.get(id)!!
        assertEquals("import-text", r.source); assertEquals(Status.LEARNING, r.status); assertEquals("Reunião do Wispr", r.title)
        assertEquals(null, r.audioPath); assertEquals(id, queued); assertTrue(r.durationMs >= 20_000)
        assertEquals(listOf("Ana", "Beto"), rec.segments(id).map { it.speaker })
        assertEquals(listOf(id), rec.search("começar").map { it.recordingId })
        // falantes com nome próprio entram no cartão "Quem falou"
        assertTrue(com.plad.shared.model.SpeakerNames.canName(rec.segments(id)))
    }

    @Test fun textImportWithoutUsableTextFails() = runBlocking {
        val e = assertFailsWith<IllegalArgumentException> { com.plad.app.importer.TextImporter.import("  \n ", null, rec, settings) { error("não enfileira") } }
        assertTrue(e.message!!.contains("texto"))
        assertEquals(0, db.query("SELECT COUNT(*) FROM RecordingEntity", null).use { it.moveToFirst(); it.getInt(0) })
    }

    @Test fun textImportTitleFallsBackToFirstWords() = runBlocking {
        val id = com.plad.app.importer.TextImporter.import("Ideia solta sobre o lançamento do produto no próximo mês.", null, rec, settings) {}
        assertEquals("Ideia solta sobre o lançamento do", rec.get(id)!!.title)
    }
}
