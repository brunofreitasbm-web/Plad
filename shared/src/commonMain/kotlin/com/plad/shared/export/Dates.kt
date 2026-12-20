package com.plad.shared.export

import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.Instant

private fun two(n: Int) = n.toString().padStart(2, '0')

/** "20/12/2026 · 14h30" */
internal fun dateTime(ms: Long, tz: TimeZone = TimeZone.currentSystemDefault()): String {
    val d = Instant.fromEpochMilliseconds(ms).toLocalDateTime(tz)
    return "${two(d.dayOfMonth)}/${two(d.monthNumber)}/${d.year} · ${two(d.hour)}h${two(d.minute)}"
}

/** "2026-12" e "2026-12-20 14h30", usados em nomes de pastas e arquivos. */
internal fun monthKey(ms: Long, tz: TimeZone = TimeZone.currentSystemDefault()): String {
    val d = Instant.fromEpochMilliseconds(ms).toLocalDateTime(tz)
    return "${d.year}-${two(d.monthNumber)}"
}
internal fun dayTimeKey(ms: Long, tz: TimeZone = TimeZone.currentSystemDefault()): String {
    val d = Instant.fromEpochMilliseconds(ms).toLocalDateTime(tz)
    return "${monthKey(ms, tz)}-${two(d.dayOfMonth)} ${two(d.hour)}h${two(d.minute)}"
}

/** "1h28" ou "42 min" */
internal fun duration(ms: Long): String {
    val m = ms / 60_000
    return if (m >= 60) "${m / 60}h${two((m % 60).toInt())}" else "$m min"
}

internal fun clock(ms: Long): String = "${ms / 60_000}:${two((ms / 1000 % 60).toInt())}"
