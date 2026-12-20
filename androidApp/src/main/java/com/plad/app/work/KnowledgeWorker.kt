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
        repo.update(rec.copy(status = Status.LEARNING))
        val segments = repo.segments(rec.id)
        if (AppGraph.settings.get(KnowledgeSettings.enabled)) {
            // Aprender é um bônus: se falhar (sem internet, sem chave), a análise segue com a transcrição original.
            try {
                val learned = KnowledgeAgent(AppGraph.llm, AppGraph.glossary, AppGraph.settings).learn(rec, segments)
                if (learned != segments) repo.saveSegments(rec.id, learned)
            } catch (e: CancellationException) { throw e } catch (_: Exception) { }
        }
        repo.update(rec.copy(status = Status.ANALYZING))
        return Result.success()
    }
}
