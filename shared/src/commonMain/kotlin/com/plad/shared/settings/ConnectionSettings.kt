package com.plad.shared.settings

object ConnectionSettings {
    val assemblyKey = text("conn.assemblyKey", "", "Conexões", "Chave do AssemblyAI",
        "Serve para transformar a gravação em texto. Fica guardada com criptografia no celular.", secret = true)
    val maxSpeakers = slider("conn.maxSpeakers", 0, 0, 10, "Conexões", "Máximo de falantes",
        help = "0 deixa o serviço descobrir sozinho quantas pessoas falam.")
    val vocabLimit = slider("conn.vocabLimit", 200, 0, 1000, "Conexões", "Termos do glossário enviados na transcrição",
        help = "Siglas e jargões confirmados ajudam o serviço a escrever certo. 0 desliga.", advanced = true)

    val all: List<Setting<*>> = listOf(assemblyKey, maxSpeakers, vocabLimit)
}
