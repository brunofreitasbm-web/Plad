package com.plad.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

// STUB (Task 3 substitui). Entrada: inputData "recordingId" (Long).
class KnowledgeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = Result.success()
}
