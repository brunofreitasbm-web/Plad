package com.plad.app.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.plad.app.sync.DriveSyncWorker
import java.util.concurrent.TimeUnit

/** Encadeia transcrever -> aprender -> analisar -> enviar ao Drive. Chamar de novo para a mesma gravação só retoma se a cadeia anterior terminou. */
object ProcessingQueue {
    fun enqueue(ctx: Context, recordingId: Long) {
        val data = workDataOf("recordingId" to recordingId)
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        fun step(w: Class<out ListenableWorker>) = OneTimeWorkRequest.Builder(w)
            .setInputData(data).setConstraints(net).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        WorkManager.getInstance(ctx).beginUniqueWork("plad-process-$recordingId", ExistingWorkPolicy.KEEP, step(TranscribeWorker::class.java))
            .then(step(KnowledgeWorker::class.java)).then(step(AnalyzeWorker::class.java)).then(step(DriveSyncWorker::class.java))
            .enqueue()
    }
}
