package com.plad.shared.ai

import com.plad.shared.model.GlossaryRepository
import com.plad.shared.model.Llm
import com.plad.shared.model.RecordingRepository
import com.plad.shared.model.SearchHit
import com.plad.shared.model.SpeakerNames
import com.plad.shared.model.withNames

/** Pergunta sobre uma gravação (recordingId) ou sobre todas (null). [glossary] é opcional: com ele, o chat usa as siglas do usuário. */
class ChatService(
    private val llm: Llm,
    private val recordings: RecordingRepository,
    private val glossary: GlossaryRepository? = null,
) {
    suspend fun ask(question: String, recordingId: Long?): String {
        val rec = recordingId?.let { recordings.get(it) }
        val terms = glossary?.forContext(rec?.client, null, 50)?.let(::glossaryContext).orEmpty()
        val termsNote = if (terms.isNotEmpty()) "\n\nGlossário do usuário (use estas siglas):\n$terms" else ""
        if (rec != null) {
            val segs = recordings.segments(rec.id)
            if (segs.isEmpty()) return "Esta gravação ainda não tem transcrição."
            // com os nomes escolhidos, a IA e as respostas falam "Bruno" em vez de "Falante A"
            return llm.complete(SYSTEM, "Pergunta: $question$termsNote", transcriptContext(rec, segs.withNames(rec.speakerNames)))
        }
        val hits = searchAny(question)
        if (hits.isEmpty()) return "Não encontrei nada sobre isso nas suas gravações."
        val byId = hits.map { it.recordingId }.distinct().associateWith { recordings.get(it) }
        val trechos = hits.joinToString("\n") { h ->
            val r = byId[h.recordingId]
            "- Gravação #${h.recordingId} \"${r?.title.orEmpty()}\" (${r?.let { date(it.startedAt) } ?: "?"}), minuto ${clock(h.startMs)}: ${SpeakerNames.apply(h.snippet, r?.speakerNames.orEmpty())}"
        }
        return llm.complete(SYSTEM, "Trechos encontrados:\n$trechos$termsNote\n\nPergunta: $question")
    }

    /**
     * A busca do repositório exige todas as palavras (AND); uma pergunta inteira quase nunca casa.
     * Busca cada palavra-chave (sem as vazias) e ordena os trechos pelo número de palavras que casam (OR com relevância).
     */
    private suspend fun searchAny(question: String): List<SearchHit> {
        val words = Regex("[\\p{L}\\p{N}]+").findAll(question.lowercase()).map { it.value }.toList()
        val keys = words.filter { it !in STOP && it.length > 1 }.distinct().ifEmpty { words.distinct() }
        val score = linkedMapOf<Pair<Long, Long>, Pair<SearchHit, Int>>()
        for (k in keys) for (h in recordings.search(k)) {
            val id = h.recordingId to h.startMs
            score[id] = h to ((score[id]?.second ?: 0) + 1)
        }
        return score.values.sortedByDescending { it.second }.map { it.first }.take(MAX_HITS)
    }

    private companion object {
        // shortcut: lista curta de palavras vazias do português e limite fixo de trechos; upgrade: busca FTS com OR e rank (bm25).
        const val MAX_HITS = 20
        val STOP = ("o a os as um uma uns umas de do da dos das em no na nos nas por pelo pela para com sem sobre entre até ao aos à às " +
            "que qual quais quem como quando onde porque e ou mas se já não sim isso isto esse essa este esta aquele aquela " +
            "é são era foi ficou ficaram ser sido estar está estava tem têm ter teve há haver fazer fez disse falou falamos me meu minha eu você nós").split(' ').toSet()

        const val SYSTEM = "Responda em português do Brasil, só com base na conversa ou nos trechos dados. Cite sempre a gravação, a data e o minuto de onde veio cada informação. Se a resposta não estiver lá, diga que não encontrou."

        /** dd/MM/aaaa (UTC), sem depender de biblioteca de datas. */
        fun date(ms: Long): String {
            val z = ms.floorDiv(86_400_000L) + 719_468
            val era = z.floorDiv(146_097); val doe = z - era * 146_097
            val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val d = doy - (153 * mp + 2) / 5 + 1
            val m = if (mp < 10) mp + 3 else mp - 9
            val y = yoe + era * 400 + if (m <= 2) 1 else 0
            return "${d.toString().padStart(2, '0')}/${m.toString().padStart(2, '0')}/$y"
        }
    }
}
