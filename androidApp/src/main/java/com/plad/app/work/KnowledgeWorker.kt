package com.plad.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.plad.app.AppGraph
import com.plad.shared.knowledge.KnowledgeAgent
import com.plad.shared.model.Status
import com.plad.shared.settings.KnowledgeSettings
import kotlinx.coroutines.CancellationException

/** Entre a transcrição e a análise. Entrada: inputData "recordingId" (Long). */
class KnowledgeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val repo = AppGraph.recordings
        val rec = repo.get(inputData.getLong("recordingId", -1)) ?: return Result.failure()
        repo.update((repo.get(rec.id) ?: rec).copy(status = Status.LEARNING))
        val segments = repo.segments(rec.id)
        if (AppGraph.settings.get(KnowledgeSettings.enabled)) {
            // Aprender é um bônus: erro passageiro (429/5xx, sem rede) tenta de novo; só depois do limite a análise segue sem aprender.
            try {
                val learned = KnowledgeAgent(AppGraph.llm, AppGraph.glossary, AppGraph.settings).learn(rec, segments)
                if (learned != segments) repo.saveSegments(rec.id, learned)
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                if (shouldRetry(e, runAttemptCount)) return Result.retry()
            }
        }
        repo.update((repo.get(rec.id) ?: rec).copy(status = Status.ANALYZING))
        return Result.success()
    }
}
