package com.plad.shared.settings

object ConnectionSettings {
    // Task 3
    val claudeKey = text("conn.claudeKey", "", "Conexões", "Chave do Claude", "Cole aqui a chave da API da Anthropic.", secret = true)
    val claudeModel = choice(
        "conn.claudeModel", "claude-opus-5-5",
        listOf("claude-opus-5-5" to "Claude Opus 5.5 (mais capaz)", "claude-sonnet-5-5" to "Claude Sonnet 5.5 (mais barato)", "claude-haiku-5-5" to "Claude Haiku 5.5 (o mais barato)"),
        "Conexões", "Modelo do Claude", "Modelos menores custam menos, mas analisam com menos profundidade.",
    )

    val all: List<Setting<*>> = listOf(
        claudeKey, claudeModel, // Task 3
        // TODO(Connection): registrar aqui os ajustes desta área (use switch/slider/choice/text)
    )
}
