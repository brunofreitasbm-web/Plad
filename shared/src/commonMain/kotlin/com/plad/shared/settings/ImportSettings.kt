package com.plad.shared.settings

object ImportSettings {
    const val G = "Importar texto"
    val charsPerSecond = slider("import.charsPerSecond", 15, 5, 40, G, "Velocidade da fala (tempos sintéticos)", unit = " letras/s",
        help = "Texto sem horários ganha tempos estimados por esta velocidade. Só serve para ordenar e para o \"min\" da análise.", advanced = true)
    val chunkChars = slider("import.chunkChars", 400, 100, 2000, G, "Tamanho máximo de cada trecho", unit = " letras", step = 50,
        help = "Parágrafos maiores que isso são divididos nas frases, para a leitura e a busca ficarem boas.", advanced = true)

    val all: List<Setting<*>> = listOf(charsPerSecond, chunkChars)
}
