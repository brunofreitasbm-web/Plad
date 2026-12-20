package com.plad.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.plad.app.export.PdfExporter
import com.plad.app.export.shareToWhatsApp
import com.plad.app.ui.PladRoot
import com.plad.shared.export.reportToHtml
import com.plad.shared.settings.WhatsappSettings
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PladRoot { id, text, attachPdf -> share(id, text, attachPdf) } }
    }

    private fun share(id: Long, text: String, attachPdf: Boolean) = lifecycleScope.launch {
        val pdf = if (attachPdf) runCatching { buildPdf(id) }.getOrNull() else null   // sem PDF, o texto segue mesmo assim
        shareToWhatsApp(this@MainActivity, text, pdf, AppGraph.settings.get(WhatsappSettings.app) == "business")
    }

    private suspend fun buildPdf(id: Long): File {
        val rec = AppGraph.recordings.get(id)!!
        val html = reportToHtml(rec, AppGraph.recordings.report(id)!!, false, AppGraph.recordings.segments(id))
        val dir = File(cacheDir, "export").apply { mkdirs() }       // pasta do FileProvider do compartilhar
        return PdfExporter.export(this, html, File(dir, "relatorio-$id.pdf"))
    }
}
