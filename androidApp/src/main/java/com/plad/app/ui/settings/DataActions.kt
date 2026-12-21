package com.plad.app.ui.settings

import android.app.Activity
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
    var importText by remember { mutableStateOf(false) }
    fun backup() = BackupZip(AppGraph.recordings, AppGraph.glossary, AppGraph.settings)

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        // O Google devolve erro (e não só "cancelado") quando o app ainda não foi configurado no Google Cloud: nunca deixe isso derrubar o app.
        msg = if (it.resultCode != Activity.RESULT_OK) "Conexão cancelada."
        else runCatching { DriveClient.saveResult(ctx, it.data) }
            .fold({ "Google Drive conectado." }, { e -> DriveClient.explain(e) })
        driveOn = runCatching { DriveClient.connected(ctx) }.getOrDefault(false)
        if (!driveOn && msg == "Google Drive conectado.") msg = "Não deu para conectar. Tente de novo."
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
            else scope.launch {
                msg = runCatching {
                    val pi = DriveClient.consentIntent(ctx)
                    if (pi != null) { consent.launch(IntentSenderRequest.Builder(pi).build()); "" }
                    else { driveOn = DriveClient.connected(ctx); "Google Drive conectado." }
                }.getOrElse { e -> DriveClient.explain(e) }
            }
        }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if (driveOn) "Desconectar o Google Drive" else "Conectar o Google Drive") }
        OutlinedButton({ export.launch("plad-backup.zip") }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Salvar um backup") }
        OutlinedButton({ import.launch(arrayOf("application/zip", "application/octet-stream")) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Restaurar um backup") }
        OutlinedButton({ importText = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Importar texto (transcrição de outro app)") }
        if (importText) ImportTextDialog({ importText = false }) { msg = it }
        if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodyMedium)
    }
}
