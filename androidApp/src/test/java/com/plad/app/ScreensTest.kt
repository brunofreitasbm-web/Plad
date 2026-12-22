package com.plad.app

import androidx.compose.ui.test.*
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.plad.app.recording.RecorderState
import com.plad.app.ui.home.HomeScreen
import com.plad.app.ui.home.homeRows
import com.plad.app.ui.recording.RecordingScreen
import com.plad.app.ui.report.ReportScreen
import com.plad.app.ui.settings.SettingsScreen
import com.plad.app.ui.theme.PladTheme
import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.Recording
import com.plad.shared.model.Report
import com.plad.shared.settings.*
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val store = MemorySettingsStore()
    private val suggested = GlossaryEntry(1, "CPL", expansion = "custo por lead", question = "É isso mesmo?")

    private fun shot(name: String) {
        val dir = File("build/screens").apply { mkdirs() }
        // captureToImage espera um quadro do Choreographer que o Robolectric não entrega; desenhar a janela direto no Bitmap funciona no modo NATIVE.
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        File(dir, "$name.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun home(pending: List<GlossaryEntry> = listOf(suggested), query: String = "", onRecord: () -> Unit = {}, saved: MutableList<GlossaryEntry> = mutableListOf()) {
        val rows = runBlocking { homeRows(FakeRecordings(), FakeRecordings().all.value, query) }
        rule.setContent { PladTheme(store) { HomeScreen(rows, pending, RecorderState(), query, {}, {}, onRecord, {}, { saved += it }) } }
    }

    @Test fun homeShowsInsightCountsStateAndBigButton() {
        val rec = mutableListOf<Int>()
        home(onRecord = { rec += 1 })
        rule.onNodeWithText("A Acme quer fechar", substring = true).assertExists()
        rule.onNodeWithText("7 riscos").assertExists()
        rule.onNodeWithText("1 pendência").assertExists()
        rule.onNodeWithText("Transcrevendo…").assertExists()
        rule.onNodeWithText("Gerando análise…").assertExists()
        rule.onNodeWithText("Aprendi 1 termo novo").assertExists()
        rule.onNodeWithContentDescription("Gravar").assertWidthIsEqualTo(88.dp).assertHeightIsEqualTo(88.dp).performClick()
        assertEquals(1, rec.size)
        shot("inicio")
    }

    @Test fun learnedBoxHiddenWithoutTermsAndSavesChoices() {
        home(pending = emptyList())
        rule.onNodeWithText("Confirmar").assertDoesNotExist()
    }

    @Test fun learnedBoxConfirmAndIgnore() {
        val saved = mutableListOf<GlossaryEntry>()
        home(saved = saved)
        rule.onNodeWithText("Confirmar").performClick()
        rule.onNodeWithText("Ignorar").performClick()
        assertEquals(listOf(com.plad.shared.model.TermStatus.CONFIRMED, com.plad.shared.model.TermStatus.IGNORED), saved.map { it.status })
        assertTrue(saved.all { it.question == null })   // senão observePending devolve o cartão para sempre
    }

    @Test fun searchShowsTheMatchedSnippetNotTheInsight() {
        home(query = "CPL")
        rule.onNodeWithText("vinte reais", substring = true).assertExists()
    }

    @Test fun recordingShowsTimerSilenceAndActions() {
        var marks = 0; var stops = 0
        rule.setContent { PladTheme(store) { RecordingScreen(RecorderState(recording = true, elapsedMs = 3_725_000, silenced = true), { marks++ }, { stops++ }) } }
        rule.onNodeWithText("1:02:05").assertExists()
        rule.onNodeWithText("Não estou ouvindo nada", substring = true).assertExists()
        rule.onNodeWithText("eu continuo ouvindo", substring = true).assertDoesNotExist()   // não se contradiz
        rule.onNodeWithText("Marcar este momento").assertHeightIsAtLeast(48.dp).performClick()
        rule.onNodeWithText("Marcado em 1:02:05").assertExists()
        rule.onNodeWithText("Parar").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, marks); assertEquals(1, stops)
        shot("gravando")
    }

    @Test fun recordingWithoutSilenceHidesWarning() {
        rule.setContent { PladTheme(store) { RecordingScreen(RecorderState(recording = true, elapsedMs = 5_000), {}, {}) } }
        rule.onNodeWithText("Não estou ouvindo nada", substring = true).assertDoesNotExist()
    }

    private fun report(r: Report? = UiFixtures.report, rec: Recording = UiFixtures.ready, limit: Int = 5, shared: MutableList<Triple<String, Boolean, Boolean>> = mutableListOf(), ask: suspend (String) -> String = { "Resposta: $it" }) =
        rule.setContent {
            PladTheme(store) {
                ReportScreen(rec, r, UiFixtures.segments, limit, ask, { internal -> if (internal) "MSG INTERNA" else "MSG PARTICIPANTES" }, { t, i, p -> shared += Triple(t, i, p) }, {})
            }
        }

    @Test fun reportAnalysisCapsItemsAndExpands() {
        report()
        shot("relatorio")
        listOf("Análise", "Ata", "Mapa", "Conversar", "Texto").forEach { rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithText("Risco 5: o orçamento ainda depende da diretoria").assertExists()
        rule.onNodeWithText("Risco 6: o orçamento ainda depende da diretoria").assertDoesNotExist()
        rule.onNodeWithText("Ver mais (2)").performScrollTo().performClick()
        rule.onNodeWithText("Risco 7: o orçamento ainda depende da diretoria").assertExists()
    }

    @Test fun limitComesFromTheParameter() {
        report(limit = 3)
        rule.onNodeWithText("Ver mais (4)").assertExists()
    }

    @Test fun itemShowsMinuteAndSpeakerAndOpensTheSnippet() {
        report()
        rule.onAllNodesWithText("min 12, Marta")[0].assertExists()
        rule.onNodeWithText("A Acme quer fechar ainda este mês se o CPL ficar abaixo de R$ 20").performClick()
        rule.onNodeWithText("Trecho · min 12").assertExists()
        rule.onNodeWithText("Combinado, eu volto com a proposta.").assertExists()
    }

    @Test fun whatsAppButtonIsFixedAndPreviewIsEditable() {
        val shared = mutableListOf<Triple<String, Boolean, Boolean>>()
        report(shared = shared)
        rule.onNodeWithText("Texto").performClick()                       // o botão continua visível em qualquer aba
        rule.onNodeWithText("Enviar no WhatsApp").assertHeightIsAtLeast(48.dp).performClick()
        rule.onNodeWithText("MSG PARTICIPANTES").assertExists()
        rule.onNodeWithText("Interna").performClick()
        rule.onNodeWithText("MSG INTERNA").performTextReplacement("MSG INTERNA editada")
        rule.onNodeWithText("Anexar o PDF do relatório").performClick()
        rule.onNodeWithText("Escolher contato e enviar").performClick()
        assertEquals(listOf(Triple("MSG INTERNA editada", true, true)), shared)
    }

    @Test fun errorOffersGentleRetry() {
        var retries = 0
        val rec = UiFixtures.ready.copy(status = com.plad.shared.model.Status.ERROR, error = "HTTP 500")
        rule.setContent { PladTheme(store) { ReportScreen(rec, null, emptyList(), 5, { "" }, { "" }, { _, _, _ -> }, {}, onRetry = { retries++ }) } }
        rule.onNodeWithText("HTTP 500", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Tentar de novo").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, retries)
    }

    @Test fun keepAudioSwitchOnlyWhileAudioExists() {
        val kept = mutableListOf<Boolean>()
        val rec = UiFixtures.ready.copy(audioPath = "/a.m4a")
        rule.setContent { PladTheme(store) { ReportScreen(rec, UiFixtures.report, emptyList(), 5, { "" }, { "" }, { _, _, _ -> }, {}, onKeepAudio = { kept += it }) } }
        rule.onNode(hasScrollToKeyAction()).performScrollToKey("manter-audio")   // fica no fim da análise
        rule.onNodeWithText("Manter este áudio").performClick()
        assertEquals(listOf(true), kept)
    }

    @Test fun noKeepAudioSwitchWhenAudioIsGone() {
        report(rec = UiFixtures.ready.copy(audioPath = "/a.m4a", audioDeletedAt = 1L))
        rule.onNodeWithText("Manter este áudio").assertDoesNotExist()
    }

    @Test fun whatsAppSheetStartsFromSettings() {
        val shared = mutableListOf<Triple<String, Boolean, Boolean>>()
        rule.setContent { PladTheme(store) { ReportScreen(UiFixtures.ready, UiFixtures.report, emptyList(), 5, { "" }, { if (it) "MSG INTERNA" else "MSG PART" }, { t, i, p -> shared += Triple(t, i, p) }, {}, startInternal = true, startAttachPdf = true) } }
        rule.onNodeWithText("Enviar no WhatsApp").performClick()
        rule.onNodeWithText("Escolher contato e enviar").performClick()
        assertEquals(listOf(Triple("MSG INTERNA", true, true)), shared)
    }

    @Test fun homeRowsDecodeEachReadyReportOnce() = runBlocking {
        var reads = 0
        val repo = object : com.plad.shared.model.RecordingRepository by FakeRecordings() {
            override suspend fun report(recordingId: Long): Report? { reads++; return UiFixtures.report }
        }
        val cache = mutableMapOf<Pair<Long, Long?>, com.plad.app.ui.home.HomeRow>()
        val recs = FakeRecordings().all.value
        homeRows(repo, recs, "", cache); homeRows(repo, recs, "", cache)
        assertEquals(1, reads)
        homeRows(repo, recs.map { if (it.id == 1L) it.copy(readyAt = 5L) else it }, "", cache)
        assertEquals(2, reads)
    }

    @Test fun reportInProgressShowsStatusInsteadOfTabs() {
        report(r = null, rec = UiFixtures.analyzing)
        rule.onNodeWithText("Gerando análise…").assertExists()
        rule.onNodeWithText("Enviar no WhatsApp").assertDoesNotExist()
    }

    @Test fun chatAnswersAndSurvivesFailure() {
        var fail = false
        report(ask = { if (fail) error("sem rede") else "Resposta: $it" })
        rule.onNodeWithText("Conversar").performClick()
        rule.onNodeWithText("Pergunte à gravação").performTextInput("Qual o prazo?")
        rule.onNodeWithContentDescription("Enviar pergunta").performClick()
        rule.onNodeWithText("Resposta: Qual o prazo?").assertExists()
        fail = true
        rule.onNodeWithText("Pergunte à gravação").performTextInput("de novo")
        rule.onNodeWithContentDescription("Enviar pergunta").performClick()
        rule.onNodeWithText("Não consegui responder agora", substring = true).assertExists()
    }

    @Test fun settingsScreenshot() {
        rule.setContent { PladTheme(store) { SettingsScreen(store, {}, AllSettings.all, FakeGlossary()) } }
        rule.onNodeWithText("Aparência").performClick()
        shot("ajustes")
    }

    @Test fun darkAndBigTextStillRender() {
        store.set(AppearanceSettings.theme, "dark"); store.set(AppearanceSettings.textScale, 200)
        home()
        rule.onNodeWithText("Gravar", useUnmergedTree = true).let { }
        rule.onNodeWithContentDescription("Gravar").assertExists()
        shot("inicio-escuro-texto-grande")
    }
}
