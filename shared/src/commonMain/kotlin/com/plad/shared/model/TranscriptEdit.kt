package com.plad.shared.model

/** Edição do texto de um trecho da transcrição. Mantém falante e tempos; a busca (FTS) acompanha porque os trechos são regravados pelo repositório. */
object TranscriptEdit {
    /** Troca o texto do trecho [original] (achado por falante, tempos e texto). Devolve a lista nova, ou nulo se o texto é vazio, igual ou o trecho não existe mais. */
    fun replace(segments: List<Segment>, original: Segment, newText: String): List<Segment>? {
        val text = newText.trim()
        if (text.isEmpty() || text == original.text) return null
        val i = segments.indexOfFirst { it.speaker == original.speaker && it.startMs == original.startMs && it.endMs == original.endMs && it.text == original.text }
        if (i < 0) return null
        return segments.toMutableList().also { it[i] = it[i].copy(text = text) }
    }

    /** Lê, troca e regrava os trechos da gravação. true se salvou. Não mexe no relatório. */
    suspend fun save(repo: RecordingRepository, recordingId: Long, original: Segment, newText: String): Boolean {
        val next = replace(repo.segments(recordingId), original, newText) ?: return false
        repo.saveSegments(recordingId, next)
        return true
    }
}
