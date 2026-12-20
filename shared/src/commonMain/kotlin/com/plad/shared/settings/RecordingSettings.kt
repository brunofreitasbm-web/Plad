package com.plad.shared.settings

object RecordingSettings {
    private const val G = "Gravação"
    val kbps = slider("rec.kbps", 32, 16, 128, G, "Qualidade do áudio", "kbps", 8, "Mais alto soa melhor e ocupa mais espaço. 32 já é bom para voz (cerca de 14 MB por hora).", advanced = true)
    val blockMinutes = slider("rec.blockMinutes", 10, 1, 30, G, "Tamanho de cada bloco", "min", help = "A gravação é salva em blocos. Se o celular travar, só se perde o bloco atual.", advanced = true)
    val maxHours = slider("rec.maxHours", 4, 1, 8, G, "Limite de uma gravação", "h", help = "A gravação para sozinha ao chegar neste tempo.")
    val warnPercent = slider("rec.warnPercent", 80, 50, 95, G, "Avisar ao chegar em", "%", 5, "Aviso discreto quando a gravação chegar a esta parte do limite.")
    val minFreeMb = slider("rec.minFreeMb", 300, 100, 2000, G, "Espaço livre mínimo", "MB", 50, "Não começa a gravar se houver menos espaço que isso.", advanced = true)
    val resume = switch("rec.resume", true, G, "Continuar depois de uma interrupção", "Se entrar uma ligação ou o sistema fechar o app, a gravação volta sozinha e a falha fica marcada.", advanced = true)
    val discreet = switch("rec.discreetNotification", true, G, "Notificação discreta", "Sem som, com ícone neutro e escondida na tela bloqueada.")
    val vibrate = switch("rec.vibrate", true, G, "Vibrar ao começar, marcar e parar", "Uma vibração curta confirma sem você olhar a tela.")
    val shortcuts = switch("rec.shortcuts", true, G, "Widget e atalho do ícone", "Permite começar a gravar pelo widget \"Gravar\" e por \"Gravar agora\" ao segurar o ícone.")
    val waveform = switch("rec.waveform", true, G, "Ondas na tela de gravação", "Mostra o volume da voz enquanto grava. Só lê o microfone com a tela de gravação aberta.")
    val waveSensitivity = slider("rec.waveSensitivity", 3, 1, 5, G, "Sensibilidade das ondas", help = "Mais alto mostra também sons fracos; mais baixo mostra só o que está alto.", advanced = true)

    val all: List<Setting<*>> = listOf(kbps, blockMinutes, maxHours, warnPercent, minFreeMb, resume, discreet, vibrate, shortcuts, waveform, waveSensitivity)
}
