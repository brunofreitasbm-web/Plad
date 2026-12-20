package com.plad.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.plad.app.AppGraph
import com.plad.shared.ai.ClaudeException
import com.plad.shared.ai.ReportBuilder
import com.plad.shared.model.Status
import com.plad.shared.settings.KnowledgeSettings
import kotlinx.coroutines.CancellationException
import java.io.IOException

/** Entrada: inputData "recordingId" (Long). Em qualquer falha a transcrição e o áudio ficam intactos. */
class AnalyzeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val repo = AppGraph.recordings
        val rec = repo.get(inputData.getLong("recordingId", -1)) ?: return Result.failure()
        try {
            val glossary = AppGraph.glossary.forContext(rec.client, null, AppGraph.settings.get(KnowledgeSettings.termsSent))
            val report = ReportBuilder(AppGraph.llm, AppGraph.settings).build(rec, repo.segments(rec.id), glossary)
            repo.saveReport(rec.id, report)
            // etiquetas ficam no Report; Recording só guarda o título
            repo.update(rec.copy(title = report.titulo.ifBlank { rec.title }, status = Status.READY, readyAt = System.currentTimeMillis(), error = null))
            return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sem internet ou Claude sobrecarregado: a fila tenta de novo, até MAX_TRIES.
            val transient = e is IOException || (e is ClaudeException && e.retryable)
            if (transient && runAttemptCount < MAX_TRIES) return Result.retry()
            repo.update(rec.copy(status = Status.ERROR, error = e.message ?: "Falha ao gerar a análise."))
            return Result.failure()
        }
    }

    private companion object { const val MAX_TRIES = 5 }
}
