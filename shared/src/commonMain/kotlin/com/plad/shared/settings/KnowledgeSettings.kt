package com.plad.shared.settings

object KnowledgeSettings {
    private const val G = "Análise com IA"
    val enabled = switch("kn.enabled", true, G, "Aprender siglas e jargões", "O app anota os termos que se repetem e usa nas próximas gravações.")
    val autoConfirm = switch("kn.autoConfirm", true, G, "Confirmar termos sozinho", "Confirma um termo novo depois de ele aparecer várias vezes com o mesmo significado.")
    val confirmAfter = slider("kn.confirmAfter", 3, 1, 10, G, "Confirmar depois de", "aparições", help = "Quantas vezes o termo precisa aparecer com a mesma definição.")
    val maxSteps = slider("kn.maxSteps", 6, 1, 12, G, "Passos máximos do agente", "passos", help = "Limite de consultas que a IA faz ao glossário por gravação.", advanced = true)
    val minConfidence = choice("kn.minConfidence", "media", listOf("baixa" to "Baixa", "media" to "Média", "alta" to "Alta"), G, "Confiança para sugerir", "Só sugere termos em que a IA tem pelo menos esta confiança.")
    val onlyConfirmed = switch("kn.onlyConfirmed", true, G, "Corrigir a transcrição só com termos confirmados", "Desligado, termos ainda sugeridos também corrigem o texto.")
    val termsSent = slider("kn.termsSent", 200, 10, 1000, G, "Termos enviados ao Claude na análise", "termos", help = "Quantos termos confirmados entram no contexto da análise do Claude. (Os enviados ao serviço de transcrição são limitados em Conexões.)", advanced = true)
    val askOnlyDoubt = switch("kn.askOnlyDoubt", true, G, "Perguntar só quando houver dúvida", "Não pergunta sobre termos que já têm significado.")

    /** Nível de confiança mínima em número. */
    fun minConfidenceValue(level: String) = when (level) { "baixa" -> 0.3; "alta" -> 0.7; else -> 0.5 }

    val all: List<Setting<*>> = listOf(enabled, autoConfirm, confirmAfter, maxSteps, minConfidence, onlyConfirmed, termsSent, askOnlyDoubt)
}
