package com.plad.app.calls

import android.media.AudioManager

/** Decide quando uma chamada de um app vigiado começou e acabou. Só lógica: o serviço de acessibilidade alimenta com o app em primeiro plano e o modo de áudio. */
class CallDetector(private val watched: () -> Set<String>, private val endPolls: Int = 2) {
    enum class Event { NONE, STARTED, ENDED }

    var source = "mic"; private set
    private var active = false
    private var quiet = 0

    fun update(foregroundPkg: String?, audioMode: Int): Event {
        val inCall = audioMode == AudioManager.MODE_IN_COMMUNICATION
        if (!active) {
            if (inCall && foregroundPkg != null && foregroundPkg in watched()) {
                active = true; quiet = 0; source = sourceOf(foregroundPkg)
                return Event.STARTED
            }
            return Event.NONE
        }
        quiet = if (inCall) 0 else quiet + 1
        if (quiet < endPolls) return Event.NONE
        active = false
        return Event.ENDED
    }

    companion object {
        fun parse(csv: String) = csv.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

        fun sourceOf(pkg: String) = when {
            pkg.startsWith("com.whatsapp") -> "whatsapp"
            pkg.startsWith("com.google.android.apps.tachyon") || pkg.startsWith("com.google.android.apps.meetings") -> "meet"
            else -> "call"
        }
    }
}
