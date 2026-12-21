package com.plad.app.importer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import com.plad.app.AppGraph
import com.plad.app.work.ProcessingQueue
import com.plad.shared.model.Recording
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

object AudioImporter {
    /** Copia o áudio para o armazenamento do app, cria a gravação e põe na fila. Devolve o id. */
    suspend fun import(ctx: Context, uri: Uri, enqueue: (Long) -> Unit = { ProcessingQueue.enqueue(ctx, it) }): Long {
        val name = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment ?: "áudio"
        val ext = name.substringAfterLast('.', "m4a").takeIf { it.length in 2..4 } ?: "m4a"
        val dir = File(ctx.filesDir, "recordings").apply { mkdirs() }
        val dest = File(dir, "import-${System.currentTimeMillis()}.$ext")
        (ctx.contentResolver.openInputStream(uri) ?: error("Não consegui abrir o arquivo escolhido.")).use { i -> dest.outputStream().use { i.copyTo(it) } }
        val duration = runCatching {
            MediaMetadataRetriever().run { try { setDataSource(dest.path); extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() } finally { release() } }
        }.getOrNull() ?: 0L
        val id = AppGraph.recordings.insert(Recording(
            title = name.substringBeforeLast('.'), startedAt = System.currentTimeMillis(), durationMs = duration,
            source = "import", audioPath = dest.path))
        enqueue(id)
        return id
    }
}

/**
 * Recebe "Compartilhar > Plad" de qualquer app: áudio (arquivo) ou transcrição em texto (texto compartilhado, .txt, .md, .srt, .vtt).
 * Sem nada na intent (aberta pela tela de Ajustes ou Início), abre o seletor de arquivos de áudio.
 */
class ImportActivity : ComponentActivity() {
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) start(uri) else finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        val shared = if (intent.action == Intent.ACTION_SEND) intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) else null
        val sharedText = if (intent.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT) else null
        when {
            shared != null && isText(intent.type) -> startText { TextImporter.importUri(applicationContext, shared) }
            shared != null -> start(shared)
            !sharedText.isNullOrBlank() -> startText { TextImporter.import(sharedText, intent.getStringExtra(Intent.EXTRA_SUBJECT)) { ProcessingQueue.enqueueFromTranscript(applicationContext, it) } }
            else -> picker.launch(arrayOf("audio/*"))
        }
    }

    private fun isText(type: String?) = type != null && (type.startsWith("text/") || type == "application/x-subrip")

    /** Importa texto fora da tela (escopo do processo, como o áudio) e avisa o resultado. */
    private fun startText(block: suspend () -> Long) {
        val app = applicationContext
        Toast.makeText(app, "Importando o texto...", Toast.LENGTH_SHORT).show()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val msg = runCatching { block() }.fold({ "Texto importado. Vou analisar assim que houver internet." }, { it.message ?: "Não consegui importar o texto." })
            launch(Dispatchers.Main) { Toast.makeText(app, msg, Toast.LENGTH_LONG).show() }
        }
        setResult(Activity.RESULT_OK); finish()
    }

    private fun start(uri: Uri) {
        val app = applicationContext
        Toast.makeText(app, "Importando o áudio...", Toast.LENGTH_SHORT).show()
        // Escopo do processo: a cópia continua mesmo se esta tela fechar.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val msg = runCatching { AudioImporter.import(app, uri) }.fold({ "Áudio importado. Vou transcrever assim que houver internet." }, { it.message ?: "Não consegui importar o áudio." })
            launch(Dispatchers.Main) { Toast.makeText(app, msg, Toast.LENGTH_LONG).show() }
        }
        setResult(Activity.RESULT_OK); finish()
    }
}
