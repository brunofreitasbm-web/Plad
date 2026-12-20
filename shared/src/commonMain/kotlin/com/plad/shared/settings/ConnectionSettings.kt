package com.plad.shared.settings

object ConnectionSettings {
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

    val all: List<Setting<*>> = listOf<Setting<*>>(
        // TODO(Connection): registrar aqui os ajustes desta área (use switch/slider/choice/text)
    ) + drive
}
