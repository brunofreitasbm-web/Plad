package com.plad.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.plad.app.ui.settings.SettingsScreen
import com.plad.app.ui.theme.PladTheme
import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.TermStatus
import com.plad.shared.settings.MemorySettingsStore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals

// Sem janela alta: o Robolectric entra em laço ao medir texto de diálogo numa janela de 1600 dp.
@RunWith(RobolectricTestRunner::class)
class VocabularyTest {
    @get:Rule val rule = createComposeRule()

    @Test fun vocabularyLivesUnderAnalysisAndEditsManually() {
        val gl = FakeGlossary(listOf(GlossaryEntry(1, "CPL", expansion = "custo por lead", status = TermStatus.CONFIRMED)))
        val store = MemorySettingsStore()
        rule.setContent { PladTheme(store) { SettingsScreen(store, {}, emptyList(), gl) } }
        rule.onNodeWithText("Análise").performClick()
        rule.onNodeWithText("CPL").performScrollTo().assertExists()
        rule.onNodeWithText("Adicionar termo").performScrollTo().performClick()
        rule.onNodeWithText("Termo ou sigla").performTextInput("ROI")
        rule.onNodeWithText("Salvar").performClick()
        rule.waitForIdle()
        assertEquals(listOf("CPL", "ROI"), gl.entries.value.map { it.term })
        rule.onNodeWithText("Buscar termo").performScrollTo().performTextInput("RO")
        rule.onNodeWithText("CPL").assertDoesNotExist()
    }
}
