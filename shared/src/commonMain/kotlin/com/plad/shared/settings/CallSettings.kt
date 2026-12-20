package com.plad.shared.settings

object CallSettings {
    private const val G = "Modo chamadas"
    val detect = switch("calls.detect", true, G, "Detectar chamadas", "Precisa do serviço de acessibilidade ligado nas configurações do Android.")
    val apps = text("calls.apps", "com.google.android.apps.tachyon,com.google.android.apps.meetings,com.whatsapp,com.whatsapp.w4b", G, "Apps vigiados",
        "Nomes de pacote separados por vírgula. Padrão: Google Meet e WhatsApp (comum e Business).", advanced = true)
    val start = choice("calls.start", "ask", listOf("ask" to "Perguntar antes", "auto" to "Começar sozinho"), G, "Ao detectar uma chamada",
        "\"Começar sozinho\" só funciona se o seu aparelho deixar o app ligar o microfone em segundo plano; senão o app pergunta.")
    val stopAtEnd = switch("calls.stopAtEnd", true, G, "Parar quando a chamada acabar")

    val all: List<Setting<*>> = listOf(detect, apps, start, stopAtEnd)
}
