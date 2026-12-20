package com.plad.app.ui

import com.plad.shared.model.Recording
import com.plad.shared.model.Status
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dateFmt = DateTimeFormatter.ofPattern("dd/MM · HH:mm")

fun dateLabel(epochMs: Long): String = dateFmt.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

fun recordingTitle(r: Recording) = r.title.ifBlank { "Gravação de ${dateLabel(r.startedAt)}" }

/** 1h28, 12 min, menos de 1 min. */
fun durationLabel(ms: Long): String {
    val min = ms / 60_000
    return when { min >= 60 -> "${min / 60}h${(min % 60).toString().padStart(2, '0')}"; min >= 1 -> "$min min"; else -> "menos de 1 min" }
}

/** Cronômetro: 05:07 ou 1:05:07. */
fun clock(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600; val m = s % 3600 / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

/** Passos mostrados na barra: gravado, transcrito, análise, pronto. */
fun stepOf(s: Status): Int = when (s) {
    Status.RECORDED, Status.UPLOADING -> 1
    Status.TRANSCRIBING, Status.LEARNING -> 2
    Status.ANALYZING -> 3
    Status.READY -> 4
    Status.ERROR -> 0
}

fun statusLabel(s: Status): String = when (s) {
    Status.RECORDED -> "Gravado. Já vou enviar…"
    Status.UPLOADING -> "Enviando o áudio…"
    Status.TRANSCRIBING -> "Transcrevendo…"
    Status.LEARNING -> "Aprendendo seus termos…"
    Status.ANALYZING -> "Gerando análise…"
    Status.READY -> "Tudo pronto. Sua análise está aqui."
    Status.ERROR -> "Algo deu errado. Toque para ver."
}
