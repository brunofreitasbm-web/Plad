package com.plad.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivity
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
import androidx.core.view.WindowCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.plad.app.AppGraph
import com.plad.app.recording.RecorderController
import com.plad.app.work.ProcessingQueue
import com.plad.app.ui.home.HomeScreen
import com.plad.app.ui.home.homeRows
import com.plad.app.ui.home.HomeFilter
import com.plad.app.ui.home.HomeRow
import com.plad.app.ui.home.RowAction
import com.plad.app.ui.home.availableFilters
import com.plad.app.ui.home.orderRecordings
import com.plad.app.export.buildReportFile
import com.plad.app.export.shareReportFile
import android.widget.Toast
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.plad.shared.settings.AppearanceSettings
import com.plad.app.ui.recording.RecordingScreen
import com.plad.app.ui.report.ReportScreen
import com.plad.app.ui.settings.DataActions
import com.plad.app.ui.settings.SettingsScreen
import com.plad.app.ui.theme.LocalBrand
import com.plad.app.ui.theme.PladTheme
import com.plad.shared.ai.ChatService
import com.plad.shared.export.WhatsAppMessageBuilder
import com.plad.shared.model.*
import com.plad.shared.settings.RecordingSettings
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
    val appScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    PladTheme(g.settings) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val nav = rememberNavController()
            // Ícones da barra de status e de navegação: contrastam com a cor da paleta onde ela encosta na borda, senão com o fundo.
            val route = nav.currentBackStackEntryAsState().value?.destination?.route ?: "home"
            val lightBg = MaterialTheme.colorScheme.background.luminance() > 0.5f
            val lightBrand = LocalBrand.current.surface.luminance() > 0.5f
            val activity = LocalActivity.current
            LaunchedEffect(route, lightBg, lightBrand) {
                val w = activity?.window ?: return@LaunchedEffect
                WindowCompat.getInsetsController(w, w.decorView).run {
                    isAppearanceLightStatusBars = if (route == "recording" || route.startsWith("report")) lightBrand else lightBg
                    isAppearanceLightNavigationBars = if (route == "recording" || route == "home") lightBrand else lightBg
                }
            }
            NavHost(nav, "home") {
                composable("home") {
                    val recs by g.recordings.observeAll().collectAsState(emptyList())
                    val pending by g.glossary.observePending().collectAsState(emptyList())
                    val recorder by RecorderController.state.collectAsState()
                    var query by rememberSaveable { mutableStateOf("") }
                    var filter by rememberSaveable { mutableStateOf(HomeFilter.ALL) }
                    val filters = availableFilters(recs)
                    val shown = if (filter in filters) filter else HomeFilter.ALL   // sem nada a filtrar, volta para "Todas"
                    // na busca vale tudo (inclusive arquivadas); sem busca, o filtro escolhido
                    val ordered = if (query.isBlank()) orderRecordings(recs, shown) else recs.sortedBy { it.archived }
                    val rows by produceState(emptyList<HomeRow>(), ordered, query) { value = homeRows(g.recordings, ordered, query) }
                    val scope = rememberCoroutineScope()
                    val swipeRight by g.settings.flow(AppearanceSettings.swipeRight).collectAsState(g.settings.get(AppearanceSettings.swipeRight))
                    val swipeLeft by g.settings.flow(AppearanceSettings.swipeLeft).collectAsState(g.settings.get(AppearanceSettings.swipeLeft))
                    val undoSeconds by g.settings.flow(AppearanceSettings.undoSeconds).collectAsState(g.settings.get(AppearanceSettings.undoSeconds))
                    val longPress by g.settings.flow(AppearanceSettings.longPressMenu).collectAsState(g.settings.get(AppearanceSettings.longPressMenu))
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
                        filters = filters, filter = shown, onFilter = { filter = it },
                        onAction = { rec, a ->
                            // lê de novo do banco: o cartão pode estar desatualizado
                            scope.launch {
                                g.recordings.get(rec.id)?.let {
                                    g.recordings.update(when (a) {
                                        RowAction.PIN -> it.copy(pinned = !it.pinned)
                                        RowAction.STAR -> it.copy(starred = !it.starred)
                                        RowAction.ARCHIVE -> it.copy(archived = !it.archived)
                                        else -> it
                                    })
                                }
                            }
                        },
                        onSave = { rec, f ->
                            scope.launch {
                                runCatching { shareReportFile(ctx, buildReportFile(ctx, rec, g.recordings.report(rec.id), f, g.recordings.segments(rec.id)), f) }
                                    .onFailure { Toast.makeText(ctx, "Não consegui gerar o arquivo.", Toast.LENGTH_LONG).show() }
                            }
                        },
                        onDelete = { rec ->
                            // escopo do app: a barra "Desfazer" pode fechar depois de sair da tela
                            appScope.launch {
                                ProcessingQueue.cancel(ctx, rec.id)
                                g.recordings.delete(rec.id)
                                rec.audioPath?.let { File(it).delete() }
                            }
                        },
                        swipeRight = swipeRight, swipeLeft = swipeLeft, undoSeconds = undoSeconds, longPressMenu = longPress,
                    )
                }
                composable("recording") {
                    val st by RecorderController.state.collectAsState()
                    var was by remember { mutableStateOf(false) }
                    LaunchedEffect(st.recording) { if (st.recording) was = true else if (was) nav.popBackStack() }
                    RecordingScreen(st, { RecorderController.mark(ctx) }, { RecorderController.stop(ctx) }, waveform = g.settings.get(RecordingSettings.waveform))
                }
                composable("report/{id}", listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    val id = entry.arguments!!.getLong("id")
                    val rec by produceState<Recording?>(null, id) { g.recordings.observeAll().collect { l -> value = l.firstOrNull { it.id == id } } }
                    val scope = rememberCoroutineScope()
                    val r = rec ?: return@composable
                    val report by produceState<Report?>(null, r.status) { value = g.recordings.report(id) }
                    var segVersion by remember { mutableIntStateOf(0) }   // sobe a cada edição, para reler os trechos
                    val segments by produceState(emptyList<Segment>(), id, segVersion) { value = g.recordings.segments(id) }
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
                        onAnalyze = { ProcessingQueue.enqueueAnalysis(ctx, id) },
                        onKeepAudio = { keep -> scope.launch { g.recordings.get(id)?.let { g.recordings.update(it.copy(keepAudio = keep)) } } },
                        startInternal = g.settings.get(WhatsappSettings.version) == "internal", startAttachPdf = g.settings.get(WhatsappSettings.attachPdf),
                        dark = MaterialTheme.colorScheme.background.luminance() < 0.5f,
                        speakerPrompt = g.settings.get(AppearanceSettings.speakerPrompt),
                        onSaveSpeakerNames = { names -> scope.launch { SpeakerNames.save(g.recordings, id, names) { ProcessingQueue.enqueueDriveSync(ctx, it) } } },
                        onEditSegment = { orig, text -> scope.launch { if (TranscriptEdit.save(g.recordings, id, orig, text)) segVersion++ } },
                        onReanalyze = { scope.launch { g.recordings.get(id)?.let { g.recordings.update(it.copy(status = Status.ANALYZING, error = null)) }; ProcessingQueue.enqueueAnalysis(ctx, id) } },
                    )
                }
                composable("settings") { SettingsScreen(g.settings, { nav.popBackStack() }, glossary = g.glossary, extra = { DataActions() }) }
            }
        }
    }
}
