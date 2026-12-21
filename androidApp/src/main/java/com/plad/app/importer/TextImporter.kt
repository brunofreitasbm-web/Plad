package com.plad.app.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.plad.app.AppGraph
import com.plad.app.work.ProcessingQueue
import com.plad.shared.model.Recording
import com.plad.shared.model.RecordingRepository
import com.plad.shared.model.Status
import com.plad.shared.model.TranscriptParser
import com.plad.shared.settings.ImportSettings
import com.plad.shared.settings.SettingsStore

/** Importa uma transcrição em texto (.txt, .md, .srt, .vtt, texto colado ou compartilhado): sem áudio, só as etapas depois da transcrição. */
object TextImporter {
    // shortcut: limite fixo para um arquivo escolhido por engano (vídeo, zip) não encher a memória. Upgrade: ajuste do usuário.
    private const val MAX_CHARS = 3_000_000

    /** Cria a gravação (source "import-text", sem áudio), grava os trechos e põe na fila. Devolve o id. Lança [IllegalArgumentException] se não há texto aproveitável. */
    suspend fun import(
        text: String, title: String?,
        repo: RecordingRepository = AppGraph.recordings, settings: SettingsStore = AppGraph.settings,
        now: Long = System.currentTimeMillis(), enqueue: (Long) -> Unit,
    ): Long {
        val segments = TranscriptParser.parse(text.take(MAX_CHARS), TranscriptParser.Options(settings.get(ImportSettings.charsPerSecond), settings.get(ImportSettings.chunkChars)))
        require(segments.isNotEmpty()) { "Não encontrei texto para importar." }
        val name = title?.trim().orEmpty().ifEmpty { segments.first().text.take(40).let { if (it.length == 40) it.substringBeforeLast(' ') else it }.trim() }
        val id = repo.insert(Recording(
            title = name, startedAt = now, durationMs = TranscriptParser.durationMs(segments), source = "import-text",
            status = Status.LEARNING))   // a fila começa em "aprender"; sem áudio, nada a transcrever
        repo.saveSegments(id, segments)
        enqueue(id)
        return id
    }

    /** Lê o arquivo escolhido (texto) e importa. O título é o nome do arquivo sem a extensão. */
    suspend fun importUri(ctx: Context, uri: Uri, enqueue: (Long) -> Unit = { ProcessingQueue.enqueueFromTranscript(ctx, it) }): Long {
        val name = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment
        val text = (ctx.contentResolver.openInputStream(uri) ?: error("Não consegui abrir o arquivo escolhido.")).use { it.reader(Charsets.UTF_8).readText() }
        return import(text, name?.substringBeforeLast('.'), enqueue = enqueue)
    }
}
