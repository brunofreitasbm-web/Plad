package com.plad.shared.settings

/**
 * Cada área registra os próprios ajustes em seu objeto (um arquivo por área, sem conflito entre equipes).
 * A tela de Ajustes é gerada a partir de [AllSettings.all].
 */
object AllSettings {
    val all: List<Setting<*>> get() =
        ConnectionSettings.all + AsrSettings.all + RecordingSettings.all + CallSettings.all + AnalysisSettings.all +
        KnowledgeSettings.all + WhatsappSettings.all + PrivacySettings.all + AppearanceSettings.all + ImportSettings.all
}
