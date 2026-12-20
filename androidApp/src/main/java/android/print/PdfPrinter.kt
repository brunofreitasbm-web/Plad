package android.print

import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import java.io.File

/** Fica no pacote android.print porque os callbacks do adaptador de impressão só são acessíveis de lá. */
fun printToPdf(adapter: PrintDocumentAdapter, out: File, done: (Throwable?) -> Unit) {
    val attrs = PrintAttributes.Builder()
        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
        .setResolution(PrintAttributes.Resolution("pdf", "pdf", 300, 300))
        .setMinMargins(PrintAttributes.Margins(400, 400, 400, 400)).build()
    adapter.onStart()
    adapter.onLayout(null, attrs, CancellationSignal(), object : PrintDocumentAdapter.LayoutResultCallback() {
        override fun onLayoutFinished(info: PrintDocumentInfo?, changed: Boolean) {
            val fd = ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE)
            adapter.onWrite(arrayOf(PageRange.ALL_PAGES), fd, CancellationSignal(), object : PrintDocumentAdapter.WriteResultCallback() {
                override fun onWriteFinished(pages: Array<out PageRange>?) { fd.close(); adapter.onFinish(); done(null) }
                override fun onWriteFailed(error: CharSequence?) { fd.close(); adapter.onFinish(); done(RuntimeException("PDF: $error")) }
            })
        }
        override fun onLayoutFailed(error: CharSequence?) { adapter.onFinish(); done(RuntimeException("PDF: $error")) }
    }, null)
}
