package com.plad.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.plad.app.importer.TextImporter
import kotlinx.coroutines.launch

/** Importar uma transcrição em texto: colar aqui ou escolher um arquivo (.txt, .md, .srt, .vtt). [onResult] recebe a mensagem para o usuário. */
@Composable
fun ImportTextDialog(onDismiss: () -> Unit, onResult: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun run(block: suspend () -> Long) {
        busy = true
        scope.launch {
            onResult(runCatching { block() }.fold({ "Texto importado. Vou analisar assim que houver internet." }, { it.message ?: "Não consegui importar o texto." }))
            onDismiss()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) run { TextImporter.importUri(ctx, uri) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Importar texto") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cole a transcrição (\"Nome: fala\", com ou sem horários) ou escolha um arquivo .txt, .md, .srt ou .vtt.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Texto") }, minLines = 3, maxLines = 6)
                OutlinedButton({ picker.launch(arrayOf("text/*", "application/x-subrip", "application/octet-stream")) }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy) { Text("Escolher um arquivo") }
            }
        },
        confirmButton = {
            TextButton({ run { TextImporter.import(text, null) { com.plad.app.work.ProcessingQueue.enqueueFromTranscript(ctx, it) } } }, Modifier.heightIn(min = 48.dp), enabled = text.isNotBlank() && !busy) { Text("Importar") }
        },
        dismissButton = { TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text("Cancelar") } },
    )
}
