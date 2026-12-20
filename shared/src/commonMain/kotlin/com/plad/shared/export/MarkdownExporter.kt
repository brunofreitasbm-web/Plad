package com.plad.shared.export

import com.plad.shared.model.Item
import com.plad.shared.model.Recording
import com.plad.shared.model.Report
import com.plad.shared.model.Segment
import com.plad.shared.model.withNames

/** Fonte única do relatório: o HTML (PDF e Drive) e o DOCX nascem deste markdown. Ordem: análise, ata, resumo, mapa, transcrição. */
object MarkdownExporter {
    fun export(rec: Recording, rawReport: Report, includeTranscript: Boolean = false, rawSegments: List<Segment> = emptyList()): String {
        // os nomes escolhidos para os falantes valem em todo texto exportado (Markdown, DOCX, PDF e Drive)
        val report = rawReport.withNames(rec.speakerNames)
        val segments = rawSegments.withNames(rec.speakerNames)
        val a = report.analise
        val out = StringBuilder("# ${report.titulo}\n\n${dateTime(rec.startedAt)} · ${duration(rec.durationMs)} · ${rec.source}\n")
        fun section(title: String, level: Int = 2, body: () -> Unit) {
            val mark = out.length
            out.append("\n${"#".repeat(level)} $title\n\n")
            val start = out.length
            body()
            if (out.length == start) out.setLength(mark)
        }
        fun items(title: String, list: List<Item>) = section(title, 3) { list.forEach { out.append("- ${item(it)}\n") } }

        section("Análise e conhecimento") {
            items("Insights e oportunidades", a.insights)
            items("Riscos e objeções", a.riscos)
            items("Compromissos e pendências", a.pendencias)
            items("Recomendações", a.recomendacoes)
            a.chanceFechar?.let { out.append("\n**Chance de fechar:** $it${a.justificativaChance?.let { j -> " — $j" } ?: ""}\n") }
        }
        section("Ata") {
            if (report.ata.participantes.isNotEmpty()) out.append("**Participantes:** ${report.ata.participantes.joinToString(", ")}\n")
            items("Pauta", report.ata.pauta.map { Item(it) })
            items("Deliberações", report.ata.deliberacoes)
            items("Encaminhamentos", report.ata.encaminhamentos)
        }
        section("Resumo") {
            if (report.resumo.isNotBlank()) out.append(report.resumo.trim()).append("\n")
            items("Tarefas", report.tarefas)
        }
        section("Mapa em tópicos") {
            // rebaixa os títulos do mapa para não competir com os do relatório
            report.mapaMarkdown.trim().lines().forEach { out.append(if (it.startsWith("#")) "##$it" else it).append("\n") }
        }
        if (includeTranscript) section("Transcrição") {
            segments.forEach { out.append("- **${it.speaker}** (${clock(it.startMs)}): ${it.text}\n") }
        }
        return out.toString()
    }

    private fun item(i: Item): String {
        val who = i.responsavel?.let { " — **$it**" } ?: ""
        val due = i.prazo?.let { " até $it" } ?: ""
        val at = if (i.minuto != null) " (min ${i.minuto}${i.falante?.let { ", $it" } ?: ""})" else ""
        return i.texto + who + due + at
    }
}

/**
 * Versão do relatório para quem esteve na conversa: tira riscos, recomendações, insights, chance de fechar e o mapa
 * (derivado da conversa inteira, não dá para garantir que não traz nada interno). Fica ata, deliberações, tarefas e pendências.
 */
fun Report.forParticipants(): Report = copy(
    analise = analise.copy(insights = emptyList(), riscos = emptyList(), recomendacoes = emptyList(), chanceFechar = null, justificativaChance = null),
    mapaMarkdown = "", etiquetas = emptyList(),
)
