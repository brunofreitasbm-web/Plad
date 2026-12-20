package com.plad.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.plad.app.AppGraph
import com.plad.app.backup.BackupZip
import com.plad.app.sync.DriveClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Conectar o Google Drive e fazer ou restaurar o backup. Fica no fim da tela de Ajustes. */
@Composable
fun ColumnScope.DataActions() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf("") }
    var driveOn by remember { mutableStateOf(DriveClient.connected(ctx)) }
    fun backup() = BackupZip(AppGraph.recordings, AppGraph.glossary, AppGraph.settings)

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        DriveClient.saveResult(ctx, it.data); driveOn = DriveClient.connected(ctx)
        msg = if (driveOn) "Google Drive conectado." else "Não deu para conectar. Tente de novo."
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            msg = runCatching { withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)!!.use { backup().export(it) } } }
                .fold({ "Backup salvo." }, { "Não deu para salvar o backup." })
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            msg = runCatching { withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)!!.use { backup().import(it, ctx.filesDir.resolve("recordings")) } } }
                .fold({ "Backup restaurado." }, { "Esse arquivo não parece um backup do Plad." })
        }
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Dados", style = MaterialTheme.typography.titleMedium)
        OutlinedButton({
            if (driveOn) { DriveClient.disconnect(ctx); driveOn = false; msg = "Google Drive desconectado." }
            else scope.launch { runCatching { DriveClient.consentIntent(ctx) }.onSuccess { pi ->
                if (pi != null) consent.launch(IntentSenderRequest.Builder(pi).build()) else { driveOn = DriveClient.connected(ctx); msg = "Google Drive conectado." }
            }.onFailure { msg = "Não deu para abrir o login do Google." } }
        }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if (driveOn) "Desconectar o Google Drive" else "Conectar o Google Drive") }
        OutlinedButton({ export.launch("plad-backup.zip") }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Salvar um backup") }
        OutlinedButton({ import.launch(arrayOf("application/zip", "application/octet-stream")) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Restaurar um backup") }
        if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodyMedium)
    }
}
