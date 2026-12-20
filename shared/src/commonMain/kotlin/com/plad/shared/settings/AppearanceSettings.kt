package com.plad.shared.settings

object AppearanceSettings {
    const val G = "Aparência"
    val theme = choice("ui.theme", "auto", listOf("auto" to "Automático", "light" to "Claro", "dark" to "Escuro"), G, "Tema")
    val textScale = slider("ui.textScale", 100, 80, 200, G, "Tamanho do texto", unit = "%", step = 10, help = "Aumenta ou diminui todas as letras do app.")
    val accent = choice("ui.accent", "teal", listOf("teal" to "Verde-azulado", "blue" to "Azul", "green" to "Verde", "purple" to "Roxo"), G, "Cor de destaque")
    val itemsPerBlock = slider("ui.itemsPerBlock", 5, 3, 10, G, "Itens por bloco na análise", help = "O que passar disso aparece em \"Ver mais\".")

    val all: List<Setting<*>> = listOf(theme, textScale, accent, itemsPerBlock)
}
