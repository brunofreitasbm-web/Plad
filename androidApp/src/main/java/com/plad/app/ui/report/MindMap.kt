package com.plad.app.ui.report

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.json.JSONObject

/** Mapa mental com markmap (assets/markmap), sem rede: o JavaScript e o HTML vêm dentro do app. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MindMap(markdown: String, dark: Boolean = isSystemInDarkTheme(), modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier.semantics { contentDescription = "Mapa mental da conversa" },
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.blockNetworkLoads = true
                settings.allowFileAccess = false
                setBackgroundColor(0)
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        view.evaluateJavascript("plad.render(${JSONObject.quote(markdown)}, $dark)", null)
                    }
                }
                loadUrl("file:///android_asset/markmap/index.html")
            }
        },
    )
}
