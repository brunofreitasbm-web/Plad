package com.plad.shared.ai

import com.plad.shared.model.*
import com.plad.shared.settings.AnalysisSettings as S
import com.plad.shared.settings.SettingsStore
import kotlinx.serialization.json.Json

class ReportParseException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** "[83:20] Maria: texto". O minuto bate com o "minuto" dos itens do relatório. */
fun clock(ms: Long) = "${ms / 60000}:${(ms / 1000 % 60).toString().padStart(2, '0')}"

fun transcriptContext(rec: Recording, segments: List<Segment>): String =
    "Transcrição da gravação #${rec.id} \"${rec.title}\":\n" + segments.joinToString("\n") { "[${clock(it.startMs)}] ${it.speaker}: ${it.text}" }

fun glossaryContext(glossary: List<GlossaryEntry>): String = glossary.filter { it.status == TermStatus.CONFIRMED }
    .joinToString("\n") { e -> "- ${e.term}" + (e.expansion?.let { " = $it" } ?: "") + (e.definition?.let { " (${it})" } ?: "") }

class ReportBuilder(private val llm: Llm, private val settings: SettingsStore) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    suspend fun build(rec: Recording, segments: List<Segment>, glossary: List<GlossaryEntry>): Report {
        if (segments.none { s -> s.text.any { it.isLetterOrDigit() } })
            return Report(titulo = rec.title.ifBlank { "Gravação sem fala" }, resumo = "Não houve fala nesta gravação.")
        val noSpeakers = segments.all { it.speaker == ReportPrompts.NO_SPEAKER }
        val prompt = userPrompt(rec, glossary) + if (noSpeakers) "\n\n" + ReportPrompts.NO_SPEAKER_RULES else ""
        val context = transcriptContext(rec, segments)
        var last: Exception? = null
        repeat(2) { attempt ->
            val retry = if (attempt == 0) "" else "\n\nSua resposta anterior não era um JSON válido. Responda SOMENTE com o JSON pedido."
            val raw = llm.complete(ReportPrompts.RULES, prompt + retry, context, MAX_TOKENS)
            try { return finish(parse(raw), rec).let { if (noSpeakers) withoutSpeakers(it) else it } } catch (e: Exception) { last = e }
        }
        throw ReportParseException("A IA não devolveu um relatório legível. A transcrição foi mantida; tente gerar de novo.", last)
    }

    internal fun parse(raw: String): Report {
        val a = raw.indexOf('{'); val b = raw.lastIndexOf('}')
        require(a in 0 until b) { "sem JSON" }
        return json.decodeFromString(Report.serializer(), raw.substring(a, b + 1))
    }

    /** Sem falantes reais, o relatório não mostra nomes de falantes: a IA os teria inventado. */
    private fun withoutSpeakers(r: Report): Report {
        fun l(items: List<Item>) = items.map { it.copy(falante = null) }
        val a = r.analise; val m = r.ata
        return r.copy(
            tarefas = l(r.tarefas),
            analise = a.copy(insights = l(a.insights), riscos = l(a.riscos), pendencias = l(a.pendencias), recomendacoes = l(a.recomendacoes)),
            ata = m.copy(participantes = if (settings.get(S.minutes)) listOf(ReportPrompts.NO_SPEAKER_NOTE) else emptyList(), deliberacoes = l(m.deliberacoes), encaminhamentos = l(m.encaminhamentos)),
        )
    }

    private fun effectiveFocus(rec: Recording): Focus = if (rec.focus != Focus.AUTO) rec.focus else when (settings.get(S.focus)) {
        "vendas" -> Focus.SALES; "equipe" -> Focus.TEAM; "generico" -> Focus.GENERIC; else -> Focus.AUTO
    }

    private fun userPrompt(rec: Recording, glossary: List<GlossaryEntry>): String {
        val roteiro = when (effectiveFocus(rec)) {
            Focus.SALES -> settings.get(S.promptSales)
            Focus.TEAM -> settings.get(S.promptTeam)
            Focus.GENERIC -> settings.get(S.promptGeneric)
            Focus.AUTO -> ReportPrompts.AUTO_FOCUS + "\n\n" + listOf(S.promptSales, S.promptTeam, S.promptGeneric).joinToString("\n\n") { settings.get(it) }
        }
        val blocos = listOf(S.blockInsights to "insights", S.blockRisks to "riscos", S.blockPending to "pendencias", S.blockRecommendations to "recomendacoes")
            .filter { settings.get(it.first) }.map { it.second }
        val detalhe = when (settings.get(S.detail)) {
            "enxuto" -> "frases curtas, só o essencial"; "detalhado" -> "frases completas, com contexto e justificativa"; else -> "frases claras e objetivas"
        }
        val gl = glossaryContext(glossary)
        return buildString {
            if (gl.isNotEmpty()) append("Glossário confirmado (use a sigla com a expansão de forma consistente):\n$gl\n\n")
            append(roteiro).append("\n\n")
            append("Blocos da análise a preencher: ${blocos.joinToString().ifEmpty { "nenhum" }}. No máximo ${settings.get(S.itemsPerBlock)} itens por bloco, em ordem de importância. Estilo: $detalhe.\n")
            append("Idioma do relatório: ${settings.get(S.language)}.\n")
            append("Ata: ${if (settings.get(S.minutes)) "sim" else "não"}. Mapa mental: ${if (settings.get(S.mindmap)) "sim" else "não"}. ")
            append("Título: ${if (settings.get(S.autoTitle)) "crie um curto" else "deixe vazio"}. Etiquetas: ${if (settings.get(S.autoTags)) "3 a 6" else "nenhuma"}.\n")
            append("Gere o relatório da gravação acima.")
        }
    }

    /** Aplica os ajustes também ao resultado: a IA pode ignorar uma instrução. */
    private fun finish(r: Report, rec: Recording): Report {
        val n = settings.get(S.itemsPerBlock)
        fun block(on: Boolean, l: List<Item>) = if (on) l.take(n) else emptyList()
        val a = r.analise
        // Foco escolhido pelo usuário manda; só no automático vale o que o Claude classificou.
        val vendas = when (effectiveFocus(rec)) { Focus.SALES -> true; Focus.AUTO -> a.foco == "vendas"; else -> false }
        return r.copy(
            titulo = if (settings.get(S.autoTitle) && r.titulo.isNotBlank()) r.titulo else rec.title.ifBlank { r.titulo },
            analise = a.copy(
                insights = block(settings.get(S.blockInsights), a.insights),
                riscos = block(settings.get(S.blockRisks), a.riscos),
                pendencias = block(settings.get(S.blockPending), a.pendencias),
                recomendacoes = block(settings.get(S.blockRecommendations), a.recomendacoes),
                chanceFechar = a.chanceFechar?.takeIf { vendas && it != "null" },
                justificativaChance = a.justificativaChance?.takeIf { vendas },
            ),
            ata = if (settings.get(S.minutes)) r.ata else Minutes(),
            mapaMarkdown = if (settings.get(S.mindmap)) r.mapaMarkdown else "",
            etiquetas = if (settings.get(S.autoTags)) r.etiquetas else emptyList(),
        )
    }

    private companion object { const val MAX_TOKENS = 16000 }
}
