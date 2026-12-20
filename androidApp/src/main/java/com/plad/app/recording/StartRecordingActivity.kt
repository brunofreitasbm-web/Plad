package com.plad.app.recording

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.plad.app.AppGraph
import com.plad.shared.settings.RecordingSettings

/** Transparente: o serviço de microfone só pode começar com o app visível. Liga o serviço e fecha. */
class StartRecordingActivity : ComponentActivity() {
    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { go(); finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val source = intent.getStringExtra(EXTRA_SOURCE)
        // Só widget e atalho dependem do ajuste; a notificação de chamada traz a origem.
        if (source == null && !AppGraph.settings.get(RecordingSettings.shortcuts)) {
            Toast.makeText(this, "Os atalhos de gravação estão desligados nos Ajustes.", Toast.LENGTH_LONG).show()
            finish(); return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { go(); finish() }
        else ask.launch(buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray())
    }

    private fun go() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        if (!RecorderController.state.value.recording) RecorderController.start(this, intent.getStringExtra(EXTRA_SOURCE) ?: "mic")
    }

    companion object { const val EXTRA_SOURCE = "source" }
}
