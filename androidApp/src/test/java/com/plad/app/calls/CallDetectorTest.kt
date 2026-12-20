package com.plad.app.calls

import android.media.AudioManager
import com.plad.app.calls.CallDetector.Event
import com.plad.shared.settings.CallSettings
import kotlin.test.Test
import kotlin.test.assertEquals

class CallDetectorTest {
    private val call = AudioManager.MODE_IN_COMMUNICATION
    private val normal = AudioManager.MODE_NORMAL
    private fun detector() = CallDetector({ CallDetector.parse(CallSettings.apps.default) })

    @Test fun defaultListHasMeetAndWhatsapp() {
        assertEquals(setOf("com.google.android.apps.tachyon", "com.google.android.apps.meetings", "com.whatsapp", "com.whatsapp.w4b"), CallDetector.parse(CallSettings.apps.default))
    }

    @Test fun startsOnlyForWatchedAppInCommunicationMode() {
        val d = detector()
        assertEquals(Event.NONE, d.update("com.whatsapp", normal))
        assertEquals(Event.NONE, d.update("com.android.chrome", call))
        assertEquals(Event.NONE, d.update(null, call))
        assertEquals(Event.STARTED, d.update("com.whatsapp.w4b", call))
        assertEquals("whatsapp", d.source)
    }

    @Test fun meetSource() {
        val d = detector()
        d.update("com.google.android.apps.tachyon", call)
        assertEquals("meet", d.source)
    }

    @Test fun endsAfterTwoQuietPollsAndBlipIsIgnored() {
        val d = detector()
        d.update("com.whatsapp", call)
        assertEquals(Event.NONE, d.update("com.whatsapp", normal))
        assertEquals(Event.NONE, d.update("com.whatsapp", call))   // oscilou: zera a contagem
        assertEquals(Event.NONE, d.update("com.whatsapp", normal))
        assertEquals(Event.ENDED, d.update("com.whatsapp", normal))
        assertEquals(Event.STARTED, d.update("com.whatsapp", call))   // pronto para a próxima
    }

    @Test fun customListFromSetting() {
        val d = CallDetector({ CallDetector.parse(" us.zoom.videomeetings , ,") })
        assertEquals(Event.STARTED, d.update("us.zoom.videomeetings", call))
        assertEquals("call", d.source)
    }
}
