package com.plad.shared.settings

object WhatsappSettings {
    private const val G = "WhatsApp"

    val version = choice("wa.version", "participants", listOf("participants" to "Para os participantes", "internal" to "Para mim (interna)"), G,
        "Versão padrão da mensagem", "A versão para os participantes nunca leva riscos, objeções, chance de fechar nem recomendações.")
    val internalRisks = switch("wa.internalRisks", true, G, "Incluir riscos na versão interna",
        "Só vale para a versão interna: mostra riscos, chance de fechar e recomendações.")
    val attachPdf = switch("wa.attachPdf", false, G, "Anexar o PDF do relatório", "Manda o PDF junto com a mensagem.")
    val app = choice("wa.app", "whatsapp", listOf("whatsapp" to "WhatsApp", "business" to "WhatsApp Business"), G,
        "Aplicativo para enviar", "Se o escolhido não estiver instalado, abre a lista de compartilhar do celular.")
    val header = text("wa.header", "", G, "Texto no começo", "Aparece antes do título. Pode ficar vazio.")
    val footer = text("wa.footer", "_Resumo gerado pelo Plad_", G, "Texto no fim", "Use *texto* para negrito e _texto_ para itálico, como no WhatsApp.")
    val emojis = switch("wa.emojis", true, G, "Usar emojis", "Coloca um calendário ao lado da data.")

    val all: List<Setting<*>> = listOf(version, internalRisks, attachPdf, app, header, footer, emojis)
}
