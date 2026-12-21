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

// shortcut: limite fixo de tentativas das etapas que falam com a rede; upgrade: ajuste do usuário.
internal const val MAX_TRIES = 5

/** Sem internet ou Claude sobrecarregado (429/5xx): vale tentar de novo, até [MAX_TRIES]. [attempt] = runAttemptCount. */
internal fun shouldRetry(e: Exception, attempt: Int): Boolean =
    (e is java.io.IOException || (e is com.plad.shared.ai.ClaudeException && e.retryable)) && attempt + 1 < MAX_TRIES

/** Encadeia transcrever -> aprender -> analisar -> enviar ao Drive. Chamar de novo para a mesma gravação só retoma se a cadeia anterior terminou. */
object ProcessingQueue {
    /** Reenvia só o Drive (atualiza o mesmo Doc), por exemplo depois de mudar o nome de um falante. Pedidos repetidos se fundem. */
    fun enqueueDriveSync(ctx: Context, recordingId: Long) {
        val req = OneTimeWorkRequest.Builder(DriveSyncWorker::class.java)
            .setInputData(workDataOf("recordingId" to recordingId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("plad-drive-$recordingId", ExistingWorkPolicy.REPLACE, req)
    }

    /** Só a análise (e o Drive depois), para gravação que ficou sem relatório com a análise automática desligada. Pedidos repetidos não duplicam. */
    fun enqueueAnalysis(ctx: Context, recordingId: Long) {
        val data = workDataOf("recordingId" to recordingId, "manual" to true)
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        fun step(w: Class<out ListenableWorker>) = OneTimeWorkRequest.Builder(w)
            .setInputData(data).setConstraints(net).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        WorkManager.getInstance(ctx).beginUniqueWork("plad-analyze-$recordingId", ExistingWorkPolicy.KEEP, step(AnalyzeWorker::class.java))
            .then(step(DriveSyncWorker::class.java)).enqueue()
    }

    fun enqueue(ctx: Context, recordingId: Long) {
        val data = workDataOf("recordingId" to recordingId)
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        fun step(w: Class<out ListenableWorker>) = OneTimeWorkRequest.Builder(w)
            .setInputData(data).setConstraints(net).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        WorkManager.getInstance(ctx).beginUniqueWork("plad-process-$recordingId", ExistingWorkPolicy.KEEP, step(TranscribeWorker::class.java))
            .then(step(KnowledgeWorker::class.java)).then(step(AnalyzeWorker::class.java)).then(step(DriveSyncWorker::class.java))
            .enqueue()
    }

    /** Texto importado: a transcrição já existe, então só aprender -> analisar -> Drive. Mesmo nome de trabalho da cadeia completa (cancel vale para as duas). */
    fun enqueueFromTranscript(ctx: Context, recordingId: Long) {
        val data = workDataOf("recordingId" to recordingId)
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        fun step(w: Class<out ListenableWorker>) = OneTimeWorkRequest.Builder(w)
            .setInputData(data).setConstraints(net).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        WorkManager.getInstance(ctx).beginUniqueWork("plad-process-$recordingId", ExistingWorkPolicy.KEEP, step(KnowledgeWorker::class.java))
            .then(step(AnalyzeWorker::class.java)).then(step(DriveSyncWorker::class.java))
            .enqueue()
    }

    /** Gera a análise de novo (por exemplo depois de editar a transcrição) e atualiza o Drive. Um pedido novo substitui o anterior. */
    fun enqueueAnalysis(ctx: Context, recordingId: Long) {
        val data = workDataOf("recordingId" to recordingId)
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        fun step(w: Class<out ListenableWorker>) = OneTimeWorkRequest.Builder(w)
            .setInputData(data).setConstraints(net).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        WorkManager.getInstance(ctx).beginUniqueWork("plad-analyze-$recordingId", ExistingWorkPolicy.REPLACE, step(AnalyzeWorker::class.java))
            .then(step(DriveSyncWorker::class.java)).enqueue()
    }

    /** Cancela a cadeia da gravação (ao apagá-la), para nenhuma etapa rodar sobre uma gravação que não existe mais. */
    fun cancel(ctx: Context, recordingId: Long) { WorkManager.getInstance(ctx).cancelUniqueWork("plad-process-$recordingId"); WorkManager.getInstance(ctx).cancelUniqueWork("plad-analyze-$recordingId") }
}
