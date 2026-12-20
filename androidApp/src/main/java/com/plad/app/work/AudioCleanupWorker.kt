package com.plad.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.plad.app.AppGraph
import com.plad.shared.model.RecordingRepository
import com.plad.shared.model.Status
import com.plad.shared.settings.ConnectionSettings
import com.plad.shared.settings.PrivacySettings
import com.plad.shared.settings.SettingsStore
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.concurrent.TimeUnit

class AudioCleanupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        cleanup(AppGraph.recordings, AppGraph.settings, System.currentTimeMillis())
        return Result.success()
    }

    companion object {
        /** Chamar uma vez ao abrir o app (PladApp). */
        fun schedule(ctx: Context) = WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            "plad-audio-cleanup", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequest.Builder(AudioCleanupWorker::class.java, 1, TimeUnit.HOURS).build())
    }
}

internal suspend fun cleanup(repo: RecordingRepository, settings: SettingsStore, now: Long) {
    val policy = settings.get(PrivacySettings.audioDelete)
    for (r in repo.observeAll().first()) {
        if (PrivacySettings.transcriptDroppable(r, settings.get(PrivacySettings.keepTranscript), settings.get(ConnectionSettings.driveOn), settings.get(ConnectionSettings.driveTranscript)))
            repo.saveSegments(r.id, emptyList())
        val path = r.audioPath ?: continue
        if (!PrivacySettings.audioExpired(r, policy, now)) continue
        // Apaga o .m4a final e blocos que ficaram ao lado (nome "<base>.*" ou "<base>_*"; convenção a confirmar com a gravação).
        val f = File(path)
        f.parentFile?.listFiles { x -> f.nameWithoutExtension.let { b -> x.name.startsWith("$b.") || x.name.startsWith("${b}_") } }?.forEach { it.deleteRecursively() }
        f.delete()
        markAudioDeleted(repo, r.id, now)
    }
}

/** Relê a gravação antes de gravar, para não desfazer mudanças feitas durante a limpeza. */
internal suspend fun markAudioDeleted(repo: RecordingRepository, id: Long, now: Long) {
    repo.get(id)?.let { repo.update(it.copy(audioPath = null, audioDeletedAt = now)) }
}
