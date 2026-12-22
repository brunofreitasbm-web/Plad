package com.plad.shared.settings

object ConnectionSettings {
    // Task 2
    val assemblyKey = text("conn.assemblyKey", "", "Conexões", "Chave do AssemblyAI",
        "Serve para transformar a gravação em texto. Fica guardada com criptografia no celular.", secret = true)
    val maxSpeakers = slider("conn.maxSpeakers", 0, 0, 10, "Conexões", "Máximo de falantes",
        help = "0 deixa o serviço descobrir sozinho quantas pessoas falam.")
    val vocabLimit = slider("conn.vocabLimit", 200, 0, 1000, "Conexões", "Termos do glossário enviados na transcrição",
        help = "Siglas e jargões confirmados ajudam o serviço a escrever certo. 0 desliga.", advanced = true)


    // Correções
    val speakerLabels = switch("conn.speakerLabels", true, "Conexões", "Separar quem falou", "Identifica cada pessoa na transcrição. Desligado, o texto sai sem nomes de falantes.")
    val language = choice("conn.language", "pt", listOf("pt" to "Português", "en" to "Inglês", "es" to "Espanhol"), "Conexões", "Idioma do áudio")

    // Task 3
    val claudeKey = text("conn.claudeKey", "", "Conexões", "Chave do Claude", "Cole aqui a chave da API da Anthropic.", secret = true)
    val claudeModel = choice(
        "conn.claudeModel", "claude-opus-5-6",
        listOf("claude-opus-5-6" to "Claude Opus 5.6 (mais capaz)", "claude-sonnet-5-6" to "Claude Sonnet 5.6 (mais barato)", "claude-haiku-5-5" to "Claude Haiku 5.5 (o mais barato)"),
        "Conexões", "Modelo do Claude", "Modelos menores custam menos, mas analisam com menos profundidade.",
    )
    private val replacedClaudeModels = mapOf("claude-opus-5-5" to "claude-opus-5-6", "claude-sonnet-5-5" to "claude-sonnet-5-6")

    /** Quem já tinha escolhido um modelo que saiu da lista passa para o sucessor dele. */
    fun upgradeClaudeModel(settings: SettingsStore) {
        replacedClaudeModels[settings.get(claudeModel)]?.let { settings.set(claudeModel, it) }
    }

    // region DeepSeek
    val deepseekKey = text("conn.deepseekKey", "", "Conexões", "Chave do DeepSeek",
        "Cole aqui a chave criada em platform.deepseek.com. Fica guardada com criptografia no celular.", secret = true)
    val llmProvider = choice("conn.llmProvider", "claude", listOf("claude" to "Claude", "deepseek" to "DeepSeek"), "Conexões", "IA da análise",
        "Quem escreve o relatório e aprende o glossário.")
    val asrProvider = choice("conn.asrProvider", "assemblyai", listOf("assemblyai" to "AssemblyAI (separa os falantes)", "deepseek" to "DeepSeek (sem separar os falantes)"),
        "Conexões", "Serviço de voz para texto", "O DeepSeek não separa quem falou e transcreve em pedaços de até 2 minutos.")
    val deepseekModel = choice("conn.deepseekModel", "deepseek-flash", listOf("deepseek-flash" to "DeepSeek Flash (mais barato)", "deepseek-v4-pro" to "DeepSeek V4 Pro (mais capaz)"),
        "Conexões", "Modelo do DeepSeek")
    val deepseekThinking = switch("conn.deepseekThinking", false, "Conexões", "Raciocínio do DeepSeek",
        "Ligado, o modelo pensa antes de responder: mais lento e mais caro. Desligado é o melhor para relatórios.", advanced = true)
    val asrChunkSec = slider("conn.asrChunkSec", 100, 30, 110, "Conexões", "Tamanho de cada pedaço de áudio no DeepSeek", unit = "s",
        help = "O DeepSeek aceita no máximo 120 segundos por envio, então o áudio é cortado em pedaços deste tamanho.", advanced = true)
    // endregion

    // Task 4: Google Drive
    private const val DRIVE_GROUP = "Conexões"
    val driveOn = switch("conn.drive.on", true, DRIVE_GROUP, "Enviar relatórios ao Google Drive", "Envia só textos, nunca o áudio. Precisa entrar com a conta Google.")
    val driveRoot = text("conn.drive.root", "Plad", DRIVE_GROUP, "Nome da pasta principal no Drive")
    val driveOrganize = choice("conn.drive.organize", "month", listOf("month" to "Por mês", "type" to "Por tipo de conversa", "single" to "Uma pasta só"), DRIVE_GROUP, "Como organizar as pastas")
    val driveFormat = choice("conn.drive.format", "docs", listOf("docs" to "Google Docs", "pdf" to "PDF", "both" to "Docs e PDF", "md" to "Markdown"), DRIVE_GROUP, "Formato do arquivo no Drive")
    val driveAnalysis = switch("conn.drive.analysis", true, DRIVE_GROUP, "Enviar a análise")
    val driveMinutes = switch("conn.drive.minutes", true, DRIVE_GROUP, "Enviar a ata")
    val driveSummary = switch("conn.drive.summary", true, DRIVE_GROUP, "Enviar o resumo e as tarefas")
    val driveMap = switch("conn.drive.map", true, DRIVE_GROUP, "Enviar o mapa em tópicos")
    val driveTranscript = switch("conn.drive.transcript", false, DRIVE_GROUP, "Enviar a transcrição completa", "O texto de tudo o que foi dito. O áudio nunca vai.")
    private val drive: List<Setting<*>> =
        listOf(driveOn, driveRoot, driveOrganize, driveFormat, driveAnalysis, driveMinutes, driveSummary, driveMap, driveTranscript)

    val all: List<Setting<*>> = listOf(
        assemblyKey, maxSpeakers, vocabLimit, speakerLabels, language, // Task 2 + Correções
        claudeKey, claudeModel, // Task 3
        deepseekKey, llmProvider, asrProvider, deepseekModel, deepseekThinking, asrChunkSec, // DeepSeek
    ) + drive // Task 4
}
