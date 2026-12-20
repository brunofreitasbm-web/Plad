package com.plad.app.data

import androidx.room.withTransaction
import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.GlossaryRepository
import com.plad.shared.model.Highlight
import com.plad.shared.model.Recording
import com.plad.shared.model.RecordingRepository
import com.plad.shared.model.Report
import com.plad.shared.model.SearchHit
import com.plad.shared.model.Segment
import com.plad.shared.model.TermStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** "Cê-pê éle" vira `cê* pê* éle*` (minúsculas: AND/OR/NOT em maiúsculas seriam operadores); o tokenizador do FTS ignora acento. Null = nada a buscar. */
internal fun ftsMatch(q: String): String? =
    Regex("[\\p{L}\\p{N}]+").findAll(q).joinToString(" ") { it.value.lowercase() + "*" }.ifEmpty { null }

class RoomRecordingRepository(private val db: PladDatabase) : RecordingRepository {
    private val dao = db.recordings()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun insert(r: Recording) = dao.insert(r.toEntity())
    override suspend fun update(r: Recording) = dao.update(r.toEntity())
    override suspend fun delete(id: Long) = db.withTransaction {
        dao.deleteSegments(id); dao.deleteHighlights(id); dao.deleteReport(id); dao.deleteRecording(id)
    }
    override suspend fun get(id: Long) = dao.get(id)?.toModel()
    override fun observeAll(): Flow<List<Recording>> = dao.observeAll().map { l -> l.map { it.toModel() } }

    override suspend fun saveSegments(recordingId: Long, segments: List<Segment>) = db.withTransaction {
        dao.deleteSegments(recordingId)
        dao.insertSegments(segments.map { it.copy(recordingId = recordingId).toEntity() })
    }
    override suspend fun segments(recordingId: Long) = dao.segments(recordingId).map { it.toModel() }

    override suspend fun saveReport(recordingId: Long, report: Report) =
        dao.saveReport(ReportEntity(recordingId, json.encodeToString(Report.serializer(), report)))
    override suspend fun report(recordingId: Long) = dao.report(recordingId)?.let { json.decodeFromString(Report.serializer(), it) }

    override suspend fun addHighlight(h: Highlight) = dao.addHighlight(h.toEntity())
    override suspend fun highlights(recordingId: Long) = dao.highlights(recordingId).map { it.toModel() }

    override suspend fun search(query: String, limit: Int): List<SearchHit> {
        val m = ftsMatch(query) ?: return emptyList()
        return dao.search(m, limit).map { SearchHit(it.recordingId, it.startMs, it.text.take(200)) }
    }
}

class RoomGlossaryRepository(private val db: PladDatabase) : GlossaryRepository {
    private val dao = db.glossary()

    override suspend fun find(query: String, limit: Int): List<GlossaryEntry> {
        val m = ftsMatch(query) ?: return emptyList()
        // O termo exato vem primeiro: com muitos termos de mesmo prefixo ele podia ficar fora do limite.
        val exact = dao.byKey(query.trim().lowercase())
        return ((listOfNotNull(exact)) + dao.find(m, limit)).distinctBy { it.id }.take(limit).map { it.toModel() }
    }
    override suspend fun get(id: Long) = dao.get(id)?.toModel()
    override suspend fun upsert(e: GlossaryEntry): Long {
        // Termo novo que já existe (mesma chave) atualiza o existente em vez de duplicar.
        val id = if (e.id == 0L) dao.byKey(e.term.trim().lowercase())?.id ?: 0L else e.id
        if (id == 0L) return dao.insert(e.toEntity())
        dao.update(e.copy(id = id).toEntity()); return id
    }
    override suspend fun byStatus(s: TermStatus) = dao.byStatus(s).map { it.toModel() }
    override suspend fun forContext(client: String?, area: String?, limit: Int) = dao.forContext(client, area, limit).map { it.toModel() }
    override fun observePending(): Flow<List<GlossaryEntry>> = dao.observePending().map { l -> l.map { it.toModel() } }
    override suspend fun clear() = dao.clear()
}
