package com.plad.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.plad.app.AppGraph
import com.plad.app.recording.RecorderController
import com.plad.app.work.ProcessingQueue
import com.plad.app.ui.home.HomeScreen
import com.plad.app.ui.home.homeRows
import com.plad.app.ui.home.HomeRow
import com.plad.app.ui.recording.RecordingScreen
import com.plad.app.ui.report.ReportScreen
import com.plad.app.ui.settings.DataActions
import com.plad.app.ui.settings.SettingsScreen
import com.plad.app.ui.theme.PladTheme
import com.plad.shared.ai.ChatService
import com.plad.shared.export.WhatsAppMessageBuilder
import com.plad.shared.model.*
import com.plad.shared.settings.AnalysisSettings
import com.plad.shared.settings.WhatsappSettings
import kotlinx.coroutines.launch

/**
 * Liga as quatro telas ao [AppGraph]. [onShareWhatsApp] é conectado na integração (shareToWhatsApp, Task 4).
 */
@Composable
fun PladRoot(onShareWhatsApp: (recordingId: Long, text: String, internal: Boolean, attachPdf: Boolean) -> Unit) {
    val g = AppGraph
    val ctx = LocalContext.current
    PladTheme(g.settings) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val nav = rememberNavController()
            NavHost(nav, "home") {
                composable("home") {
                    val recs by g.recordings.observeAll().collectAsState(emptyList())
                    val pending by g.glossary.observePending().collectAsState(emptyList())
                    val recorder by RecorderController.state.collectAsState()
                    var query by rememberSaveable { mutableStateOf("") }
                    val rows by produceState(emptyList<HomeRow>(), recs, query) { value = homeRows(g.recordings, recs, query) }
                    val scope = rememberCoroutineScope()
                    fun go() { if (!recorder.recording) RecorderController.start(ctx); nav.navigate("recording") }
                    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) go() }
                    HomeScreen(
                        rows, pending, recorder, query, { query = it }, { nav.navigate("report/$it") },
                        onRecord = {
                            if (recorder.recording || ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) go()
                            else ask.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        onSettings = { nav.navigate("settings") },
                        onSaveTerm = { e -> scope.launch { g.glossary.upsert(e) } },
                    )
                }
                composable("recording") {
                    val st by RecorderController.state.collectAsState()
                    var was by remember { mutableStateOf(false) }
                    LaunchedEffect(st.recording) { if (st.recording) was = true else if (was) nav.popBackStack() }
                    RecordingScreen(st, { RecorderController.mark(ctx) }, { RecorderController.stop(ctx) })
                }
                composable("report/{id}", listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    val id = entry.arguments!!.getLong("id")
                    val rec by produceState<Recording?>(null, id) { g.recordings.observeAll().collect { l -> value = l.firstOrNull { it.id == id } } }
                    val scope = rememberCoroutineScope()
                    val r = rec ?: return@composable
                    val report by produceState<Report?>(null, r.status) { value = g.recordings.report(id) }
                    val segments by produceState(emptyList<Segment>(), id) { value = g.recordings.segments(id) }
                    val chat = remember { ChatService(g.llm, g.recordings, g.glossary) }
                    ReportScreen(
                        r, report, segments, g.settings.get(AnalysisSettings.itemsPerBlock),
                        ask = { chat.ask(it, id) },
                        buildMessage = { internal ->
                            report?.let {
                                runCatching {
                                    WhatsAppMessageBuilder.build(r, it, internal, g.settings.get(WhatsappSettings.header), g.settings.get(WhatsappSettings.footer),
                                        g.settings.get(WhatsappSettings.emojis), g.settings.get(WhatsappSettings.internalRisks))
                                }.getOrNull()
                            } ?: ""
                        },
                        onShareWhatsApp = { text, internal, pdf -> onShareWhatsApp(id, text, internal, pdf) }, onBack = { nav.popBackStack() },
                        onRetry = { scope.launch { g.recordings.get(id)?.let { g.recordings.update(it.copy(status = Status.RECORDED, error = null)) }; ProcessingQueue.enqueue(ctx, id) } },
                        onKeepAudio = { keep -> scope.launch { g.recordings.get(id)?.let { g.recordings.update(it.copy(keepAudio = keep)) } } },
                        startInternal = g.settings.get(WhatsappSettings.version) == "internal", startAttachPdf = g.settings.get(WhatsappSettings.attachPdf),
                        dark = MaterialTheme.colorScheme.background.luminance() < 0.5f,
                    )
                }
                composable("settings") { SettingsScreen(g.settings, { nav.popBackStack() }, glossary = g.glossary, extra = { DataActions() }) }
            }
        }
    }
}
