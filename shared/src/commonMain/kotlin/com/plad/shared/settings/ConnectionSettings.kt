package com.plad.shared.settings

object ConnectionSettings {
    val all: List<Setting<*>> = listOf(
        text("conn.assemblyKey", "", "Conexões", "Chave do AssemblyAI", "Serve para transformar a gravação em texto. Fica guardada com criptografia no celular.", secret = true),
        slider("conn.maxSpeakers", 0, 0, 10, "Conexões", "Máximo de falantes", help = "0 deixa o serviço descobrir sozinho quantas pessoas falam."),
    )
}
