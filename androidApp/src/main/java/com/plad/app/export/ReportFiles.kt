package com.plad.app.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.plad.shared.export.DocxWriter
import com.plad.shared.export.MarkdownExporter
import com.plad.shared.export.reportToHtml
import com.plad.shared.model.Recording
import com.plad.shared.model.Report
import com.plad.shared.model.Segment
import java.io.File

/** Formatos da folha "Salvar". O arquivo é sempre o relatório completo (com a análise interna). */
enum class SaveFormat(val label: String, val ext: String, val mime: String) {
    PDF("PDF", "pdf", "application/pdf"),
    WORD("Word", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    MARKDOWN("Markdown", "md", "text/markdown"),
}

/** Gera o arquivo em cacheDir/export (a pasta do [ShareFileProvider]). Sem relatório (análise automática desligada), exporta só a transcrição. */
suspend fun buildReportFile(ctx: Context, rec: Recording, report: Report?, format: SaveFormat, segments: List<Segment> = emptyList()): File {
    val only = report == null
    val report = report ?: Report(titulo = rec.title.ifBlank { "Gravação" }, resumo = "")
    val dir = File(ctx.cacheDir, "export").apply { mkdirs() }
    val out = File(dir, "relatorio-${rec.id}.${format.ext}")
    when (format) {
        SaveFormat.PDF -> PdfExporter.export(ctx, reportToHtml(rec, report, only, segments), out)
        SaveFormat.WORD -> out.writeBytes(DocxWriter().write(rec, report, only, segments))
        SaveFormat.MARKDOWN -> out.writeText(MarkdownExporter.export(rec, report, only, segments))
    }
    return out
}

/** Abre o compartilhar do Android com o arquivo (dali o usuário salva no Drive, em Arquivos, manda por e-mail...). */
fun shareReportFile(ctx: Context, file: File, format: SaveFormat) {
    val send = Intent(Intent.ACTION_SEND).setType(format.mime)
        .putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", file))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(send, "Salvar relatório").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
