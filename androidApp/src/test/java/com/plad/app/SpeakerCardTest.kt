package com.plad.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.plad.app.ui.report.ReportScreen
import com.plad.app.ui.theme.PladTheme
import com.plad.shared.model.*
import com.plad.shared.settings.MemorySettingsStore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Janela pequena e padrão: o Robolectric entra em laço ao medir diálogo com campo de texto numa janela alta (mesmo caso do VocabularyTest).
@RunWith(RobolectricTestRunner::class)
class SpeakerCardTest {
    @get:Rule val rule = createComposeRule()
    private val store = MemorySettingsStore()
    private val two = listOf(
        Segment(1, "Falante A", 0, 42 * 60_000L, "Fala longa do primeiro participante sobre o orçamento."),
        Segment(1, "Falante B", 42 * 60_000L, 50 * 60_000L, "Resposta do segundo participante com bastante texto."),
    )
    private val rec = UiFixtures.ready.copy(readyAt = 1_000)

    private fun show(segs: List<Segment>, r: Recording = rec, prompt: Boolean = false, saved: MutableList<Map<String, String>> = mutableListOf()) = rule.setContent {
        PladTheme(store) { ReportScreen(r, UiFixtures.report, segs, 5, { "" }, { "" }, { _, _, _ -> }, {}, speakerPrompt = prompt, onSaveSpeakerNames = { saved += it }, now = 2_000) }
    }

    @Test fun cardAppearsWithTwoSpeakersAndSavesName() {
        val saved = mutableListOf<Map<String, String>>()
        show(two, saved = saved)
        rule.onNodeWithText("Texto").performScrollTo().performClick()
        rule.onNodeWithText("Quem falou").assertExists()
        rule.onNodeWithText("Falante A · 42 min").assertExists()
        rule.onNodeWithText("Falante A · 42 min").performClick()
        rule.onNodeWithText("Marta").performClick()          // sugestão tirada da ata (digitar na caixa também funciona no aparelho)
        rule.onNodeWithText("Salvar").performClick()
        assertEquals(listOf(mapOf("Falante A" to "Marta")), saved)
    }

    @Test fun namesShownInCardAndTranscript() {
        show(two, rec.copy(speakerNames = mapOf("Falante A" to "NOME-CARTAO-K9")))
        rule.onNodeWithText("Texto").performScrollTo().performClick()
        rule.onNodeWithText("NOME-CARTAO-K9 · 42 min").assertExists()
        rule.onNodeWithText("Falante A · 42 min").assertDoesNotExist()
    }

    @Test fun noCardForVozOrSingleSpeaker() {
        show(listOf(Segment(1, "Voz", 0, 1000, "a"), Segment(1, "Voz", 1000, 2000, "b")))
        rule.onNodeWithText("Texto").performScrollTo().performClick()
        rule.onNodeWithText("Quem falou").assertDoesNotExist()
    }

    @Test fun askBannerOnlyWhenEnabledFreshAndNoNames() {
        show(two, prompt = true)
        rule.onNodeWithText("Quem são essas pessoas?").assertExists()
    }

    @Test fun askBannerHiddenWhenSettingOff() {
        show(two, prompt = false)
        rule.onNodeWithText("Quem são essas pessoas?").assertDoesNotExist()
    }
}

// Edição do texto de um trecho (aba Texto). Mesma janela padrão: veja o comentário no topo.
@RunWith(RobolectricTestRunner::class)
class EditSegmentTest {
    @get:Rule val rule = createComposeRule()
    private val store = MemorySettingsStore()
    private val segs = listOf(
        Segment(1, "Ana", 0, 1000, "texto original da Ana"),
        Segment(1, "Beto", 1000, 2000, "resposta do Beto"),
    )

    private fun show(edits: MutableList<Pair<Segment, String>>, redo: MutableList<Int>, r: Recording = UiFixtures.ready.copy(speakerNames = mapOf("Ana" to "Aninha"))) = rule.setContent {
        PladTheme(store) { ReportScreen(r, UiFixtures.report, segs, 5, { "" }, { "" }, { _, _, _ -> }, {}, onEditSegment = { o, t -> edits += o to t }, onReanalyze = { redo += 1 }) }
    }

    private fun tap(text: String) {
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
        rule.onNodeWithText(text).performClick()
    }

    @Test fun tappingASegmentOpensEditorAndSavesTheRawText() {
        val edits = mutableListOf<Pair<Segment, String>>(); val redo = mutableListOf<Int>()
        show(edits, redo)
        rule.onNodeWithText("Texto").performScrollTo().performClick()
        rule.onNodeWithText("Relatório foi gerado antes desta edição").assertDoesNotExist()
        tap("resposta do Beto")
        rule.onNodeWithText("Editar texto · 00:01").assertExists()
        rule.onNodeWithText("Salvar").assertIsNotEnabled()          // nada mudou ainda
        rule.onNode(hasSetTextAction()).performTextReplacement("resposta do Beto corrigida")
        rule.onNodeWithText("Salvar").assertIsEnabled().performClick()
        assertEquals(listOf(segs[1] to "resposta do Beto corrigida"), edits)
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Relatório foi gerado antes desta edição"))
        rule.onNodeWithText("Relatório foi gerado antes desta edição").assertExists()
        rule.onNodeWithText("Gerar análise de novo").performClick()
        assertEquals(1, redo.size)
        rule.onNodeWithText("Relatório foi gerado antes desta edição").assertDoesNotExist()
    }

    @Test fun cancelLeavesEverythingAlone() {
        val edits = mutableListOf<Pair<Segment, String>>(); val redo = mutableListOf<Int>()
        show(edits, redo)
        rule.onNodeWithText("Texto").performScrollTo().performClick()
        tap("resposta do Beto")
        rule.onNodeWithText("Cancelar").performClick()
        assertTrue(edits.isEmpty())
        rule.onNodeWithText("Relatório foi gerado antes desta edição").assertDoesNotExist()
    }

    @Test fun editorShowsRawSpeakerNotTheChosenName() {
        // o original passado ao salvar tem o rótulo de verdade (Ana), mesmo que a tela mostre "Aninha"
        val edits = mutableListOf<Pair<Segment, String>>(); val redo = mutableListOf<Int>()
        show(edits, redo)
        rule.onNodeWithText("Texto").performScrollTo().performClick()
        rule.onNodeWithText("texto original da Aninha", substring = true).assertDoesNotExist()
        tap("Aninha · 00:00")
        rule.onNode(hasSetTextAction()).performTextReplacement("texto novo")
        rule.onNodeWithText("Salvar").performClick()
        assertEquals("Ana", edits.single().first.speaker)
    }
}
