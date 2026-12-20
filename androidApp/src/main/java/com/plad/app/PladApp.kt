package com.plad.app

import android.app.Application
import com.plad.app.data.PladDatabase
import com.plad.app.data.RoomGlossaryRepository
import com.plad.app.data.RoomRecordingRepository
import com.plad.app.settings.DataStoreSettingsStore
import com.plad.app.work.AudioCleanupWorker
import com.plad.shared.ai.ClaudeLlm
import com.plad.shared.ai.claudeHttpClient
import com.plad.shared.net.AssemblyAiTranscriber
import com.plad.shared.settings.ConnectionSettings

/** Injeção manual: monta o AppGraph uma vez; serviços, workers e telas leem de lá. */
class PladApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val settings = DataStoreSettingsStore(this)
        val db = PladDatabase.get(this)
        val http = claudeHttpClient()   // prazos longos: relatórios e envios de áudio de 1h30 levam minutos
        AppGraph.settings = settings
        AppGraph.recordings = RoomRecordingRepository(db)
        AppGraph.glossary = RoomGlossaryRepository(db)
        AppGraph.llm = ClaudeLlm(http, { settings.get(ConnectionSettings.claudeKey) }, { settings.get(ConnectionSettings.claudeModel) })
        AppGraph.transcriber = AssemblyAiTranscriber(http, { settings.get(ConnectionSettings.assemblyKey) })
        AudioCleanupWorker.schedule(this)
    }
}
