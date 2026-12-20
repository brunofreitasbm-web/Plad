package com.plad.app

import com.plad.shared.model.GlossaryRepository
import com.plad.shared.model.Llm
import com.plad.shared.model.RecordingRepository
import com.plad.shared.model.Transcriber
import com.plad.shared.settings.SettingsStore

/** Injeção manual: PladApp.onCreate preenche (Task 6). Workers e telas leem daqui. */
object AppGraph {
    lateinit var settings: SettingsStore
    lateinit var recordings: RecordingRepository
    lateinit var glossary: GlossaryRepository
    lateinit var llm: Llm
    lateinit var transcriber: Transcriber
}
