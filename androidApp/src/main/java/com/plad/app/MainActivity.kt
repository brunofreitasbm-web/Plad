package com.plad.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.plad.app.export.PdfExporter
import com.plad.app.export.shareToWhatsApp
import com.plad.app.ui.PladRoot
import com.plad.app.ui.theme.PladTheme
import com.plad.shared.export.forParticipants
import com.plad.shared.export.reportToHtml
import com.plad.shared.settings.PrivacySettings
import com.plad.shared.settings.WhatsappSettings
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : FragmentActivity() {
    private var locked by mutableStateOf(false)
    private companion object { var unlockedInThisProcess = false }   // processo novo (inclusive depois de morte do app) pede de novo
    private val auth = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Sem biometria nem tela de bloqueio cadastradas, não há como pedir: não trava o usuário para fora.
        val canLock = BiometricManager.from(this).canAuthenticate(auth) == BiometricManager.BIOMETRIC_SUCCESS
        locked = !unlockedInThisProcess && canLock && AppGraph.settings.get(PrivacySettings.biometric)
        setContent {
            if (locked) LockScreen { unlock() } else PladRoot { id, text, internal, attachPdf -> share(id, text, internal, attachPdf) }
        }
        if (locked) unlock()
    }

    private fun unlock() {
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { locked = false; unlockedInThisProcess = true }
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Abrir o Plad").setAllowedAuthenticators(auth).build())
    }

    private fun share(id: Long, text: String, internal: Boolean, attachPdf: Boolean) = lifecycleScope.launch {
        val pdf = if (attachPdf) runCatching { buildPdf(id, internal) }.getOrNull() else null   // sem PDF, o texto segue mesmo assim
        shareToWhatsApp(this@MainActivity, text, pdf, AppGraph.settings.get(WhatsappSettings.app) == "business")
    }

    private suspend fun buildPdf(id: Long, internal: Boolean): File {
        val rec = AppGraph.recordings.get(id)!!
        val full = AppGraph.recordings.report(id) ?: throw IllegalStateException("Sem relatório")   // o botão do WhatsApp só existe com relatório; quem chama já trata a falha
        // Versão para participantes nunca leva a análise interna; o PDF interno é o relatório inteiro, ainda sem transcrição.
        val html = reportToHtml(rec, if (internal) full else full.forParticipants(), false, emptyList())
        val dir = File(cacheDir, "export").apply { mkdirs() }       // pasta do FileProvider do compartilhar
        return PdfExporter.export(this, html, File(dir, "relatorio-$id.pdf"))
    }
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) = PladTheme(AppGraph.settings) {
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text("O Plad está bloqueado.", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))
        Button(onUnlock, Modifier.heightIn(min = 56.dp)) { Text("Desbloquear") }
    }
}
