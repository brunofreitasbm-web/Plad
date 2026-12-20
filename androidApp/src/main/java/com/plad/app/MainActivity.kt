package com.plad.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.plad.app.ui.PladRoot

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // O coordenador troca o corpo por shareToWhatsApp(...) (Task 4) na integração.
        setContent { PladRoot { _, _, _ -> } }
    }
}
