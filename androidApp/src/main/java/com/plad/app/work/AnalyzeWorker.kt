package com.plad.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.plad.app.AppGraph
import com.plad.shared.ai.ReportBuilder
import com.plad.shared.model.Recording
import com.plad.shared.model.RecordingRepository
import com.plad.shared.model.Status
import com.plad.shared.settings.AnalysisSettings
import com.plad.shared.settings.KnowledgeSettings
import kotlinx.coroutines.CancellationException

/** Entrada: inputData "recordingId" (Long). Em qualquer falha a transcrição e o áudio ficam intactos. */
class AnalyzeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val repo = AppGraph.recordings
        val rec = repo.get(inputData.getLong("recordingId", -1)) ?: return Result.failure()
        // Cadeia automática com a análise desligada: fica só a transcrição (READY, sem relatório). O pedido manual ("Gerar análise") sempre analisa.
        val manual = inputData.getBoolean("manual", false)
        if (!shouldAnalyze(AppGraph.settings, manual)) { finishWithoutReport(repo, rec); return Result.success() }
        try {
            if (manual) repo.update((repo.get(rec.id) ?: rec).copy(status = Status.ANALYZING, error = null))
            val glossary = AppGraph.glossary.forContext(rec.client, null, AppGraph.settings.get(KnowledgeSettings.termsSent))
            val report = ReportBuilder(AppGraph.llm, AppGraph.settings).build(rec, repo.segments(rec.id), glossary)
            repo.saveReport(rec.id, report)
            finishAnalysis(repo, rec, report.titulo)
            return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Sem internet ou Claude sobrecarregado: a fila tenta de novo, até MAX_TRIES.
            if (shouldRetry(e, runAttemptCount)) return Result.retry()
            repo.get(rec.id)?.let { repo.update(it.copy(status = Status.ERROR, error = e.message ?: "Falha ao gerar a análise.")) }
            return Result.failure()
        }
    }
}

/** Relê a gravação antes de gravar: título, cliente ou foco mudados durante a análise não são sobrescritos. [read] é a gravação que a análise leu. */
internal suspend fun finishAnalysis(repo: RecordingRepository, read: Recording, reportTitle: String) {
    val cur = repo.get(read.id) ?: return
    val title = if (cur.title == read.title) reportTitle.ifBlank { cur.title } else cur.title   // renomeou no meio: vale o nome do usuário
    repo.update(cur.copy(title = title, status = Status.READY, readyAt = System.currentTimeMillis(), error = null))
}

/** Análise automática desligada: a gravação fica pronta só com a transcrição, sem chamar o LLM. */
internal suspend fun finishWithoutReport(repo: RecordingRepository, read: Recording) {
    val cur = repo.get(read.id) ?: return
    repo.update(cur.copy(status = Status.READY, readyAt = System.currentTimeMillis(), error = null))
}

/** Pedido manual sempre analisa; na cadeia automática vale o ajuste "Analisar automaticamente". */
internal fun shouldAnalyze(settings: com.plad.shared.settings.SettingsStore, manual: Boolean) = manual || settings.get(AnalysisSettings.autoAnalyze)
