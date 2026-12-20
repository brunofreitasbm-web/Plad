package com.plad.shared.settings

object ConnectionSettings {
    // Task 2
    val assemblyKey = text("conn.assemblyKey", "", "Conexões", "Chave do AssemblyAI",
        "Serve para transformar a gravação em texto. Fica guardada com criptografia no celular.", secret = true)
    val maxSpeakers = slider("conn.maxSpeakers", 0, 0, 10, "Conexões", "Máximo de falantes",
        help = "0 deixa o serviço descobrir sozinho quantas pessoas falam.")
    val vocabLimit = slider("conn.vocabLimit", 200, 0, 1000, "Conexões", "Termos do glossário enviados na transcrição",
        help = "Siglas e jargões confirmados ajudam o serviço a escrever certo. 0 desliga.", advanced = true)


    // Task 3
    val claudeKey = text("conn.claudeKey", "", "Conexões", "Chave do Claude", "Cole aqui a chave da API da Anthropic.", secret = true)
    val claudeModel = choice(
        "conn.claudeModel", "claude-opus-5-5",
        listOf("claude-opus-5-5" to "Claude Opus 5.5 (mais capaz)", "claude-sonnet-5-5" to "Claude Sonnet 5.5 (mais barato)", "claude-haiku-5-5" to "Claude Haiku 5.5 (o mais barato)"),
        "Conexões", "Modelo do Claude", "Modelos menores custam menos, mas analisam com menos profundidade.",
    )

    val all: List<Setting<*>> = listOf(
        assemblyKey, maxSpeakers, vocabLimit, // Task 2
        claudeKey, claudeModel, // Task 3
    )
}
