package com.plad.shared.settings

object AppearanceSettings {
    const val G = "Aparência"
    val theme = choice("ui.theme", "auto", listOf("auto" to "Automático", "light" to "Claro", "dark" to "Escuro"), G, "Tema")
    val textScale = slider("ui.textScale", 100, 80, 200, G, "Tamanho do texto", unit = "%", step = 10, help = "Aumenta ou diminui todas as letras do app.")
    val accent = choice("ui.accent", "blue", listOf("blue" to "Névoa", "teal" to "Papel", "green" to "Sálvia", "purple" to "Grafite"), G, "Cores do app", "Cada opção tem uma versão clara e uma escura.")
    val speakerPrompt = switch("ui.speakerPrompt", true, G, "Perguntar quem são os falantes", "Quando um relatório novo tem 2 ou mais falantes, o app pergunta o nome de cada um. Você também pode editar a qualquer hora na aba Texto.")

    private val swipeOptions = listOf("pin" to "Fixar", "delete" to "Apagar", "archive" to "Arquivar", "star" to "Favoritar", "none" to "Nenhum")
    val swipeRight = choice("ui.swipeRight", "pin", swipeOptions, G, "Deslizar para a direita", "O que acontece ao deslizar uma gravação da lista para a direita.")
    val swipeLeft = choice("ui.swipeLeft", "delete", swipeOptions, G, "Deslizar para a esquerda", "O que acontece ao deslizar uma gravação da lista para a esquerda.")
    val undoSeconds = slider("ui.undoSeconds", 5, 3, 10, G, "Tempo para desfazer", unit = "s", help = "Quanto tempo a barra \"Desfazer\" fica na tela depois de apagar uma gravação.")
    val longPressMenu = switch("ui.longPressMenu", true, G, "Menu ao segurar uma gravação", "Tocar e segurar abre fixar, favoritar, arquivar, salvar e apagar.")

    val all: List<Setting<*>> = listOf(theme, textScale, accent, swipeRight, swipeLeft, undoSeconds, longPressMenu, speakerPrompt)
}
