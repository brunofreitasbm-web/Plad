package com.plad.shared.model

import kotlinx.coroutines.flow.Flow

/** Transcrição na nuvem. Implementação padrão: AssemblyAI. */
interface Transcriber {
    suspend fun transcribe(audio: ByteArray, vocabulary: List<String>, maxSpeakers: Int?): TranscriptResult
    suspend fun deleteRemote(remoteId: String)
}
data class TranscriptResult(val remoteId: String, val segments: List<Segment>)

/** Dados locais. Implementação Room em androidApp; fakes em memória nos testes. */
interface RecordingRepository {
    suspend fun insert(r: Recording): Long
    suspend fun update(r: Recording)
    /** Apaga a gravação, os trechos, os destaques e o relatório (e a busca). Os arquivos de áudio são de quem chama. */
    suspend fun delete(id: Long)
    suspend fun get(id: Long): Recording?
    fun observeAll(): Flow<List<Recording>>
    suspend fun saveSegments(recordingId: Long, segments: List<Segment>)
    suspend fun segments(recordingId: Long): List<Segment>
    suspend fun saveReport(recordingId: Long, report: Report)
    suspend fun report(recordingId: Long): Report?
    suspend fun addHighlight(h: Highlight)
    suspend fun highlights(recordingId: Long): List<Highlight>
    suspend fun search(query: String, limit: Int = 20): List<SearchHit>
}

interface GlossaryRepository {
    suspend fun find(query: String, limit: Int = 10): List<GlossaryEntry>   // casa termo e variantes
    suspend fun get(id: Long): GlossaryEntry?
    suspend fun upsert(e: GlossaryEntry): Long
    suspend fun byStatus(s: TermStatus): List<GlossaryEntry>
    suspend fun forContext(client: String?, area: String?, limit: Int): List<GlossaryEntry> // confirmados, mais prováveis
    fun observePending(): Flow<List<GlossaryEntry>>                          // sugeridos + com dúvida
    suspend fun clear()
}

/** Chamadas ao Claude. A chave vem de SettingsStore (segredo). */
interface Llm {
    suspend fun complete(system: String, user: String, cachedContext: String? = null, maxTokens: Int = 4096): String
}
