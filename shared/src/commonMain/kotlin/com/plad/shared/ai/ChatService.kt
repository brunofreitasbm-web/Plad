package com.plad.shared.ai

import com.plad.shared.model.GlossaryRepository
import com.plad.shared.model.Llm
import com.plad.shared.model.RecordingRepository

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
            return llm.complete(SYSTEM, "Pergunta: $question$termsNote", transcriptContext(rec, segs))
        }
        val hits = recordings.search(question)
        if (hits.isEmpty()) return "Não encontrei nada sobre isso nas suas gravações."
        val byId = hits.map { it.recordingId }.distinct().associateWith { recordings.get(it) }
        val trechos = hits.joinToString("\n") { h ->
            val r = byId[h.recordingId]
            "- Gravação #${h.recordingId} \"${r?.title.orEmpty()}\" (${r?.let { date(it.startedAt) } ?: "?"}), minuto ${clock(h.startMs)}: ${h.snippet}"
        }
        return llm.complete(SYSTEM, "Trechos encontrados:\n$trechos$termsNote\n\nPergunta: $question")
    }

    private companion object {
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
