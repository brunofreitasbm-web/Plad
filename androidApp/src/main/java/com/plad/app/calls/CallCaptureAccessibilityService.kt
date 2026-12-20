package com.plad.app.calls

import android.accessibilityservice.AccessibilityService
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import com.plad.app.AppGraph
import com.plad.app.recording.RecorderController
import com.plad.shared.settings.CallSettings

/**
 * Durante uma chamada só um serviço de acessibilidade continua recebendo o microfone; por isso o modo chamadas
 * vive aqui. Observa o app em primeiro plano e o modo de áudio, e liga ou desliga a gravação.
 */
class CallCaptureAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var foreground: String? = null
    private val detector = CallDetector({ CallDetector.parse(AppGraph.settings.get(CallSettings.apps)) })
    private val poll = object : Runnable {
        override fun run() { check(); handler.postDelayed(this, 3000) }
    }

    override fun onServiceConnected() { handler.post(poll) }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        val pkg = e.packageName?.toString() ?: return
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg != packageName && pkg != "com.android.systemui") foreground = pkg
    }

    override fun onInterrupt() {}

    override fun onDestroy() { handler.removeCallbacks(poll); super.onDestroy() }

    private fun check() {
        val s = AppGraph.settings
        if (!s.get(CallSettings.detect)) return
        when (detector.update(foreground, getSystemService(AudioManager::class.java).mode)) {
            CallDetector.Event.STARTED ->
                if (RecorderController.state.value.recording) Unit
                else if (s.get(CallSettings.start) == "auto") RecorderController.start(this, detector.source)
                else CallNotifications.ask(this, detector.source)
            CallDetector.Event.ENDED -> {
                CallNotifications.cancel(this)
                if (s.get(CallSettings.stopAtEnd) && RecorderController.state.value.recording && RecorderController.activeSource == detector.source) RecorderController.stop(this)
            }
            CallDetector.Event.NONE -> {}
        }
    }
}
