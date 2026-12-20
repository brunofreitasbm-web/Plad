package com.plad.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.plad.app.AppGraph
import com.plad.shared.model.GlossaryRepository
import com.plad.shared.model.Recording
import com.plad.shared.model.RecordingRepository
import com.plad.shared.model.Status
import com.plad.shared.model.Transcriber
import com.plad.shared.net.AsrProgressStore
import com.plad.shared.net.DeepSeekTranscriber
import com.plad.shared.net.ResumableTranscriber
import com.plad.shared.net.TranscriptionException
import com.plad.shared.settings.ConnectionSettings
import com.plad.shared.settings.PrivacySettings
import com.plad.shared.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// shortcut: limites fixos no código. O Android interrompe workers em ~10 min, então cada execução consulta no máximo POLL_BUDGET_MS
// e devolve retry; depois de MAX_POLL_SLICES execuções a transcrição é dada como demorada demais. Upgrade: ajuste do usuário.
private const val MAX_ATTEMPTS = 5
private const val POLL_BUDGET_MS = 8 * 60_000L
private const val MAX_POLL_SLICES = 6

class TranscribeWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong("recordingId", -1)
        return try {
            val done = transcribe(id, AppGraph.recordings, AppGraph.glossary, AppGraph.settings, AppGraph.transcriber)
            when {
                done -> Result.success()
                runAttemptCount + 1 >= MAX_POLL_SLICES -> throw TranscriptionException("A transcrição demorou demais no serviço de voz.", retryable = false)
                else -> Result.retry()   // ainda processando: a próxima execução só consulta
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // O áudio nunca é tocado aqui. Erro definitivo ou tentativas esgotadas: ERROR; senão a fila tenta de novo com espera.
            val cur = AppGraph.recordings.get(id)
            val limit = if (cur?.remoteTranscriptId != null || AppGraph.transcriber is DeepSeekTranscriber) MAX_ATTEMPTS + MAX_POLL_SLICES else MAX_ATTEMPTS   // esperar também gasta tentativas
            val final = (e as? TranscriptionException)?.retryable == false || runAttemptCount + 1 >= limit
            cur?.let {
                AppGraph.recordings.update(it.copy(error = e.message ?: "Falha ao transcrever.", status = if (final) Status.ERROR else it.status))
            }
            if (final) Result.failure() else Result.retry()
        }
    }
}

/** true = segmentos salvos; false = o serviço ainda processa (o id remoto já está gravado; chame de novo só para consultar). */
internal suspend fun transcribe(id: Long, repo: RecordingRepository, glossary: GlossaryRepository, settings: SettingsStore, transcriber: Transcriber): Boolean {
    val rec = repo.get(id) ?: throw TranscriptionException("Gravação $id não encontrada.", retryable = false)
    val result = if (transcriber is DeepSeekTranscriber) {
        // Sem id remoto: o progresso (pedaços já transcritos) fica num arquivo ao lado do áudio; cada execução avança até POLL_BUDGET_MS.
        // shortcut: um JSON por gravação, sem versão; um arquivo corrompido só faz recomeçar do primeiro pedaço.
        val path = audioFile(rec).path
        repo.update(rec.copy(status = Status.UPLOADING, error = null))
        transcriber.transcribeFile(path, progressStore(File(path), id), POLL_BUDGET_MS) ?: return false
    } else if (transcriber is ResumableTranscriber) {
        // Retomada: transcrição já criada e ainda em andamento. Nunca reenvia o áudio.
        var remoteId = rec.remoteTranscriptId.takeIf { rec.status == Status.TRANSCRIBING }
        if (remoteId == null) {
            val audio = readAudio(rec)
            repo.update(rec.copy(status = Status.UPLOADING, remoteTranscriptId = null, error = null))
            remoteId = transcriber.start(audio, vocabulary(rec.client, glossary, settings), settings.get(ConnectionSettings.maxSpeakers).takeIf { it > 0 },
                settings.get(ConnectionSettings.language), settings.get(ConnectionSettings.speakerLabels))
            repo.update((repo.get(id) ?: rec).copy(status = Status.TRANSCRIBING, remoteTranscriptId = remoteId, error = null))
        }
        transcriber.await(remoteId, POLL_BUDGET_MS) ?: return false
    } else {
        val audio = readAudio(rec)
        repo.update(rec.copy(status = Status.UPLOADING, error = null))
        transcriber.transcribe(audio, vocabulary(rec.client, glossary, settings), settings.get(ConnectionSettings.maxSpeakers).takeIf { it > 0 })
    }

    repo.saveSegments(id, result.segments)
    repo.update((repo.get(id) ?: rec).copy(status = Status.LEARNING, remoteTranscriptId = result.remoteId.ifEmpty { null }, error = null))
    if (result.remoteId.isNotEmpty() && settings.get(PrivacySettings.deleteRemote)) {
        // Falha ao apagar a cópia remota não derruba a transcrição; o id fica guardado na gravação.
        try { transcriber.deleteRemote(result.remoteId) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }
    return true
}

// shortcut: o contrato Transcriber pede ByteArray; um áudio de 4 h (~60 MB) fica inteiro na memória durante o envio.
private suspend fun readAudio(rec: Recording): ByteArray = audioFile(rec).let { f -> withContext(Dispatchers.IO) { f.readBytes() } }

private fun audioFile(rec: Recording): File = rec.audioPath?.let(::File)?.takeIf { it.exists() }
    ?: throw TranscriptionException("O arquivo de áudio desta gravação não está mais no celular.", retryable = false)

private fun progressStore(audio: File, id: Long) = object : AsrProgressStore {
    private val f = File(audio.parentFile, "asr-progress-$id.json")
    override fun load() = f.takeIf { it.exists() }?.readText()
    override fun save(json: String) = f.writeText(json)
    override fun clear() { f.delete() }
}

private suspend fun vocabulary(client: String?, glossary: GlossaryRepository, settings: SettingsStore): List<String> {
    val limit = settings.get(ConnectionSettings.vocabLimit)
    return if (limit <= 0) emptyList()
    else glossary.forContext(client, null, limit).flatMap { listOf(it.term) + it.variants }.distinct().take(limit)
}
