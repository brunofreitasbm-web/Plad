package com.plad.shared.settings

import com.plad.shared.ai.ReportPrompts

object AnalysisSettings {
    private const val G = "Análise com IA"
    val autoAnalyze = switch("ai.auto", true, G, "Analisar automaticamente",
        "Desligado, o app só transcreve e não chama a IA (economiza). Na gravação, o botão \"Gerar análise\" faz a análise quando você quiser.")
    val blockInsights = switch("ai.block.insights", true, G, "Insights e oportunidades", "O que se descobriu e as ideias que surgiram.")
    val blockRisks = switch("ai.block.risks", true, G, "Riscos e objeções", "Preocupações, conflitos e o que pode dar errado.")
    val blockPending = switch("ai.block.pending", true, G, "Compromissos e pendências", "Quem prometeu o quê e o que ficou em aberto.")
    val blockRecommendations = switch("ai.block.recommendations", true, G, "Recomendações da IA", "Próximos passos e argumentos para a próxima conversa.")
    val itemsPerBlock = slider("ai.itemsPerBlock", 5, 3, 10, G, "Itens por bloco", "itens", help = "Quantos pontos aparecem em cada bloco da análise.")
    val detail = choice("ai.detail", "padrao", listOf("enxuto" to "Enxuto", "padrao" to "Padrão", "detalhado" to "Detalhado"), G, "Nível de detalhe", "Quanto texto a IA escreve em cada ponto.")
    val focus = choice("ai.focus", "auto", listOf("auto" to "Automático", "vendas" to "Vendas", "equipe" to "Gestão de equipe", "generico" to "Genérico"), G, "Foco padrão", "O app escolhe sozinho pelo assunto da conversa. Você pode trocar em cada gravação.")
    val language = choice("ai.language", "pt-BR", listOf("pt-BR" to "Português", "en" to "Inglês", "es" to "Espanhol"), G, "Idioma do relatório")
    val minutes = switch("ai.minutes", true, G, "Gerar ata", "Deliberações e encaminhamentos da conversa.")
    val mindmap = switch("ai.mindmap", true, G, "Gerar mapa mental")
    val autoTitle = switch("ai.autoTitle", true, G, "Título automático")
    val autoTags = switch("ai.autoTags", true, G, "Etiquetas automáticas")
    val promptSales = text("ai.prompt.sales", ReportPrompts.SALES, G, "Instruções de vendas", "Texto que guia a análise de conversas de vendas.", multiline = true, advanced = true)
    val promptTeam = text("ai.prompt.team", ReportPrompts.TEAM, G, "Instruções de equipe", "Texto que guia a análise de 1:1 e alinhamentos.", multiline = true, advanced = true)
    val promptGeneric = text("ai.prompt.generic", ReportPrompts.GENERIC, G, "Instruções genéricas", "Texto que guia a análise dos outros tipos de conversa.", multiline = true, advanced = true)

    val all: List<Setting<*>> = listOf(
        autoAnalyze, blockInsights, blockRisks, blockPending, blockRecommendations, itemsPerBlock, detail, focus, language,
        minutes, mindmap, autoTitle, autoTags, promptSales, promptTeam, promptGeneric,
    )
}
