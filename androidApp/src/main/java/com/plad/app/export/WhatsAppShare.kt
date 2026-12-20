package com.plad.app.export

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/** Provider próprio (nome único) para não colidir com outros FileProviders do app. O PDF deve estar em cacheDir/export. */
class ShareFileProvider : FileProvider()

/** Abre o WhatsApp (ou o Business) com o texto pronto; sem ele instalado, abre o compartilhar padrão do Android. */
fun shareToWhatsApp(ctx: Context, text: String, pdf: File?, business: Boolean) {
    val send = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_TEXT, text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (pdf != null) {
        send.type = "application/pdf"
        send.putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", pdf))
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } else send.type = "text/plain"
    try {
        ctx.startActivity(Intent(send).setPackage(if (business) "com.whatsapp.w4b" else "com.whatsapp"))
    } catch (_: ActivityNotFoundException) {
        ctx.startActivity(Intent.createChooser(send, "Enviar relatório").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
