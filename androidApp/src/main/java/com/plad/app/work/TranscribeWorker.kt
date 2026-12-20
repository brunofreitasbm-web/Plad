package com.plad.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.plad.app.AppGraph
import com.plad.shared.model.GlossaryRepository
import com.plad.shared.model.RecordingRepository
import com.plad.shared.model.Status
import com.plad.shared.model.Transcriber
import com.plad.shared.net.TranscriptionException
import com.plad.shared.settings.ConnectionSettings
import com.plad.shared.settings.PrivacySettings
import com.plad.shared.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_ATTEMPTS = 5

class TranscribeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong("recordingId", -1)
        return try {
            transcribe(id, AppGraph.recordings, AppGraph.glossary, AppGraph.settings, AppGraph.transcriber)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // O áudio nunca é tocado aqui. Erro definitivo ou tentativas esgotadas: ERROR; senão a fila tenta de novo com espera.
            val final = (e as? TranscriptionException)?.retryable == false || runAttemptCount + 1 >= MAX_ATTEMPTS
            AppGraph.recordings.get(id)?.let {
                AppGraph.recordings.update(it.copy(error = e.message ?: "Falha ao transcrever.", status = if (final) Status.ERROR else it.status))
            }
            if (final) Result.failure() else Result.retry()
        }
    }
}

internal suspend fun transcribe(id: Long, repo: RecordingRepository, glossary: GlossaryRepository, settings: SettingsStore, transcriber: Transcriber) {
    val rec = repo.get(id) ?: throw TranscriptionException("Gravação $id não encontrada.", retryable = false)
    val file = rec.audioPath?.let(::File)?.takeIf { it.exists() }
        ?: throw TranscriptionException("O arquivo de áudio desta gravação não está mais no celular.", retryable = false)
    repo.update(rec.copy(status = Status.UPLOADING, error = null))

    val limit = settings.get(ConnectionSettings.vocabLimit)
    val vocabulary = if (limit <= 0) emptyList()
        else glossary.forContext(rec.client, null, limit).flatMap { listOf(it.term) + it.variants }.distinct().take(limit)
    // shortcut: o contrato Transcriber pede ByteArray; um áudio de 4 h (~60 MB) fica inteiro na memória durante o envio.
    val audio = withContext(Dispatchers.IO) { file.readBytes() }
    val result = transcriber.transcribe(audio, vocabulary, settings.get(ConnectionSettings.maxSpeakers).takeIf { it > 0 })

    repo.saveSegments(id, result.segments)
    repo.update((repo.get(id) ?: rec).copy(status = Status.LEARNING, remoteTranscriptId = result.remoteId, error = null))
    if (settings.get(PrivacySettings.deleteRemote)) {
        // Falha ao apagar a cópia remota não derruba a transcrição; o id fica guardado na gravação.
        try { transcriber.deleteRemote(result.remoteId) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }
}
