package com.plad.shared.export

import com.plad.shared.model.Item
import com.plad.shared.model.Recording
import com.plad.shared.model.Report
import com.plad.shared.model.withNames

object WhatsAppMessageBuilder {
    /**
     * [internal] = false (participantes): só deliberações, encaminhamentos, pendências e próximos passos.
     * Riscos, objeções, chance de fechar e recomendações só entram na versão interna.
     */
    fun build(rec: Recording, rawReport: Report, internal: Boolean, header: String, footer: String, emojis: Boolean, includeRisks: Boolean = true): String {
        val report = rawReport.withNames(rec.speakerNames)   // a versão para participantes continua sem a análise interna
        val out = StringBuilder()
        if (header.isNotBlank()) out.append(header.trim()).append("\n\n")
        out.append("*Reunião – ${report.titulo}*\n")
        out.append(if (emojis) "📅 " else "").append(dateTime(rec.startedAt)).append(" · ").append(duration(rec.durationMs)).append("\n")

        fun block(title: String, items: List<Item>) {
            if (items.isEmpty()) return
            out.append("\n*$title*\n")
            items.forEach { out.append("• ").append(line(it)).append("\n") }
        }
        val a = report.analise
        val done = report.ata.encaminhamentos.map { it.texto }.toSet()
        block("Deliberações", report.ata.deliberacoes)
        block("Encaminhamentos", report.ata.encaminhamentos)
        block("Pendências", a.pendencias)
        block("Próximos passos", report.tarefas.filter { it.texto !in done })
        if (internal) {
            block("Principais insights", a.insights)
            if (includeRisks) {
                block("Riscos", a.riscos)
                if (a.chanceFechar != null) {
                    out.append("\n*Chance de fechar*\n• ${a.chanceFechar}")
                    a.justificativaChance?.let { out.append(" — $it") }
                    out.append("\n")
                }
                block("Recomendações", a.recomendacoes)
            }
        }
        if (footer.isNotBlank()) out.append("\n").append(footer.trim())
        return out.toString().trimEnd()
    }

    private fun line(i: Item): String {
        val who = i.responsavel?.let { " — *$it*" } ?: ""
        val due = i.prazo?.let { if (who.isEmpty()) " — até $it" else " até $it" } ?: ""
        return i.texto + who + due
    }
}
