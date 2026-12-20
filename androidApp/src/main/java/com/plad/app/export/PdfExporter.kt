package com.plad.app.export

import android.content.Context
import android.print.printToPdf
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Imprime o HTML do relatório num PDF (A4) usando um WebView, que precisa viver na thread principal. */
object PdfExporter {
    suspend fun export(ctx: Context, html: String, out: File): File = withContext(Dispatchers.Main) {
        out.parentFile?.mkdirs()
        val web = WebView(ctx.applicationContext)
        try {
            suspendCancellableCoroutine { k ->
                web.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        printToPdf(view.createPrintDocumentAdapter("relatorio"), out) { err ->
                            if (k.isActive) if (err == null) k.resume(Unit) else k.resumeWithException(err)
                        }
                    }
                }
                web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
            out
        } finally { web.destroy() }
    }
}
