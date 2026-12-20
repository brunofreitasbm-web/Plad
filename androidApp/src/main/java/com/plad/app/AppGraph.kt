package com.plad.app

import com.plad.shared.model.GlossaryRepository
import com.plad.shared.model.Llm
import com.plad.shared.model.RecordingRepository
import com.plad.shared.model.Transcriber
import com.plad.shared.settings.ConnectionSettings
import com.plad.shared.settings.SettingsStore

/** Injeção manual: PladApp.onCreate preenche (Task 6). Workers e telas leem daqui. */
object AppGraph {
    lateinit var settings: SettingsStore
    lateinit var recordings: RecordingRepository
    lateinit var glossary: GlossaryRepository
    lateinit var claudeLlm: Llm
    lateinit var deepSeekLlm: Llm
    lateinit var assemblyTranscriber: Transcriber
    lateinit var deepSeekTranscriber: Transcriber

    /** O provedor é lido dos ajustes a cada chamada: trocar em Ajustes vale na hora. */
    val llm: Llm get() = if (settings.get(ConnectionSettings.llmProvider) == "deepseek") deepSeekLlm else claudeLlm
    val transcriber: Transcriber get() = if (settings.get(ConnectionSettings.asrProvider) == "deepseek") deepSeekTranscriber else assemblyTranscriber
}
