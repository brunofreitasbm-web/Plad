package com.plad.app.recording

import java.util.Locale

object RecordingLimits {
    enum class Level { OK, WARN, STOP }

    fun level(elapsedMs: Long, limitMs: Long, warnPercent: Int) = when {
        elapsedMs >= limitMs -> Level.STOP
        elapsedMs * 100 >= limitMs * warnPercent -> Level.WARN
        else -> Level.OK
    }

    fun hasSpace(freeBytes: Long, minMb: Int) = freeBytes >= minMb * 1024L * 1024L

    /** 1:12:05 ou 3:07 */
    fun format(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, s % 3600 / 60, s % 60)
        else String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
    }
}
