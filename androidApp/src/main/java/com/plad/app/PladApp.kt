package com.plad.app

import android.app.Application
import com.plad.app.data.PladDatabase
import com.plad.app.data.RoomGlossaryRepository
import com.plad.app.data.RoomRecordingRepository
import com.plad.app.settings.DataStoreSettingsStore
import com.plad.app.work.AudioCleanupWorker
import com.plad.app.audio.MediaCodecAudioChunker
import com.plad.shared.audio.SilenceOptions
import com.plad.shared.settings.AsrSettings
import com.plad.shared.ai.ClaudeLlm
import com.plad.shared.ai.DeepSeekLlm
import com.plad.shared.ai.claudeHttpClient
import com.plad.shared.net.AssemblyAiTranscriber
import com.plad.shared.net.DeepSeekTranscriber
import com.plad.shared.settings.ConnectionSettings

/** Injeção manual: monta o AppGraph uma vez; serviços, workers e telas leem de lá. */
class PladApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val settings = DataStoreSettingsStore(this)
        ConnectionSettings.upgradeClaudeModel(settings)
        val db = PladDatabase.get(this)
        val http = claudeHttpClient()   // prazos longos: relatórios e envios de áudio de 1h30 levam minutos
        AppGraph.settings = settings
        AppGraph.recordings = RoomRecordingRepository(db)
        AppGraph.glossary = RoomGlossaryRepository(db)
        AppGraph.claudeLlm = ClaudeLlm(http, { settings.get(ConnectionSettings.claudeKey) }, { settings.get(ConnectionSettings.claudeModel) })
        AppGraph.deepSeekLlm = DeepSeekLlm(http, { settings.get(ConnectionSettings.deepseekKey) }, { settings.get(ConnectionSettings.deepseekModel) },
            { settings.get(ConnectionSettings.deepseekThinking) })
        AppGraph.assemblyTranscriber = AssemblyAiTranscriber(http, { settings.get(ConnectionSettings.assemblyKey) })
        AppGraph.deepSeekTranscriber = DeepSeekTranscriber(http, { settings.get(ConnectionSettings.deepseekKey) }, MediaCodecAudioChunker(),
            { settings.get(ConnectionSettings.asrChunkSec) },
            trim = { if (settings.get(AsrSettings.trimSilence)) SilenceOptions(settings.get(AsrSettings.silenceDb), settings.get(AsrSettings.silenceMinSec) * 1000L) else null })
        AudioCleanupWorker.schedule(this)
    }
}
