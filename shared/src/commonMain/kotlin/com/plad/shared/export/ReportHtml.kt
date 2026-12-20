package com.plad.shared.export

import com.plad.shared.model.Recording
import com.plad.shared.model.Report
import com.plad.shared.model.Segment

/** O mesmo HTML serve ao PDF e ao Drive (que o converte em Google Docs). */
fun reportToHtml(rec: Recording, report: Report, includeTranscript: Boolean, segments: List<Segment>): String =
    "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>${esc(report.titulo)}</title>" +
        "<style>body{font-family:sans-serif;line-height:1.4}h1{font-size:22pt}h2{font-size:16pt;margin-top:18pt}h3{font-size:12pt}</style></head><body>" +
        markdownToHtml(MarkdownExporter.export(rec, report, includeTranscript, segments)) + "</body></html>"

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
private fun inline(s: String) = esc(s).replace(Regex("\\*\\*(.+?)\\*\\*"), "<b>$1</b>")

/** Só o que o markdown do Plad usa: títulos, listas aninhadas por recuo, negrito e parágrafos. */
internal fun markdownToHtml(md: String): String {
    val out = StringBuilder()
    var depth = 0
    fun closeTo(d: Int) { while (depth > d) { out.append("</ul>"); depth-- } }
    for (line in md.lines()) {
        val li = Regex("^(\\s*)[-*] (.*)").matchEntire(line)
        if (li != null) {
            val d = li.groupValues[1].length / 2 + 1
            while (depth < d) { out.append("<ul>"); depth++ }
            closeTo(d)
            out.append("<li>${inline(li.groupValues[2])}</li>")
            continue
        }
        closeTo(0)
        val h = Regex("^(#{1,6}) (.*)").matchEntire(line)
        when {
            h != null -> { val n = h.groupValues[1].length; out.append("<h$n>${inline(h.groupValues[2])}</h$n>") }
            line.isNotBlank() -> out.append("<p>${inline(line)}</p>")
        }
    }
    closeTo(0)
    return out.toString()
}
