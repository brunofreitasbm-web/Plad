package com.plad.shared.settings

/** Ajustes do envio do áudio à transcrição. */
object AsrSettings {
    private const val G = "Conexões"
    val trimSilence = switch("asr.trimSilence", false, G, "Cortar silêncios longos antes de transcrever",
        "Economiza por hora de áudio e evita palavras inventadas no silêncio. Só vale para o DeepSeek; muda o áudio enviado (a cópia é temporária, o original não é tocado).")
    val silenceMinSec = slider("asr.silenceMinSec", 8, 3, 30, G, "Silêncio mínimo para cortar", unit = "s", help = "Só pausas deste tamanho ou maiores são cortadas.", advanced = true)
    val silenceDb = slider("asr.silenceDb", 45, 25, 70, G, "Limiar de silêncio", unit = "dB abaixo do máximo",
        help = "Abaixo desse nível o trecho conta como silêncio. Maior = só silêncio bem profundo; menor = corta também ruído de fundo.", advanced = true)

    val all: List<Setting<*>> = listOf(trimSilence, silenceMinSec, silenceDb)
}
