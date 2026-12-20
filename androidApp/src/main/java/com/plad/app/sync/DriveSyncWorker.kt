package com.plad.app.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.plad.app.AppGraph
import com.plad.app.export.PdfExporter
import com.plad.shared.export.DOC_MIME
import com.plad.shared.export.DriveApi
import com.plad.shared.export.DriveException
import com.plad.shared.export.MarkdownExporter
import com.plad.shared.export.driveFileName
import com.plad.shared.export.driveFolders
import com.plad.shared.export.reportToHtml
import com.plad.shared.model.Report
import com.plad.shared.settings.ConnectionSettings as C
import java.io.File
import java.io.IOException

/** Entrada: inputData "recordingId" (Long). Envia só textos; o áudio nunca passa por aqui. */
class DriveSyncWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val s = AppGraph.settings
        if (!s.get(C.driveOn) || !DriveClient.connected(ctx)) return Result.success()
        val id = inputData.getLong("recordingId", -1)
        val rec = AppGraph.recordings.get(id) ?: return Result.success()
        val report = AppGraph.recordings.report(id) ?: return Result.success()
        return try {
            val token = DriveClient.token(ctx) ?: return Result.success()   // precisa entrar de novo: a tela de Ajustes avisa
            val api = DriveApi { token }
            val parent = driveFolders(s.get(C.driveRoot).ifBlank { "Plad" }, s.get(C.driveOrganize), rec, report)
                .fold<String, String?>(null) { up, name -> api.folder(name, up) }!!

            val shown = filtered(report, s.get(C.driveAnalysis), s.get(C.driveMinutes), s.get(C.driveSummary), s.get(C.driveMap))
            val transcript = s.get(C.driveTranscript)
            val segments = if (transcript) AppGraph.recordings.segments(id) else emptyList()
            val name = driveFileName(rec, report)
            val format = s.get(C.driveFormat)

            var docId = rec.driveDocId
            if (format == "docs" || format == "both") {
                val html = reportToHtml(rec, shown, transcript, segments)
                docId = api.put(name, parent, html.encodeToByteArray(), "text/html", convertTo = DOC_MIME, knownId = rec.driveDocId)
            }
            if (format == "pdf" || format == "both") {
                val pdf = PdfExporter.export(ctx, reportToHtml(rec, shown, transcript, segments), File(ctx.cacheDir, "export/drive-$id.pdf"))
                val pdfId = api.put("$name.pdf", parent, pdf.readBytes(), "application/pdf", knownId = if (format == "pdf") rec.driveDocId else null)
                if (format == "pdf") docId = pdfId
                pdf.delete()
            }
            if (format == "md") {
                docId = api.put("$name.md", parent, MarkdownExporter.export(rec, shown, transcript, segments).encodeToByteArray(), "text/markdown", knownId = rec.driveDocId)
            }
            if (docId != rec.driveDocId) AppGraph.recordings.update(AppGraph.recordings.get(id)!!.copy(driveDocId = docId))
            Result.success()
        } catch (e: DriveException) {
            if (e.status == 401) DriveClient.forget(ctx)
            if (e.status == 401 || e.status == 429 || e.status >= 500) retryOrFail() else Result.failure()
        } catch (e: IOException) {
            retryOrFail()
        }
    }

    private fun retryOrFail() = if (runAttemptCount < 5) Result.retry() else Result.failure()

    /** Só o que o usuário liberou para o Drive. */
    private fun filtered(r: Report, analysis: Boolean, minutes: Boolean, summary: Boolean, map: Boolean) = r.copy(
        analise = if (analysis) r.analise else r.analise.copy(insights = emptyList(), riscos = emptyList(), pendencias = emptyList(), recomendacoes = emptyList(), chanceFechar = null, justificativaChance = null),
        ata = if (minutes) r.ata else r.ata.copy(participantes = emptyList(), pauta = emptyList(), deliberacoes = emptyList(), encaminhamentos = emptyList()),
        resumo = if (summary) r.resumo else "", tarefas = if (summary) r.tarefas else emptyList(),
        mapaMarkdown = if (map) r.mapaMarkdown else "",
    )
}
