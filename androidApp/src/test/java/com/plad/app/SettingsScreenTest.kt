package com.plad.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.plad.app.ui.settings.SettingsScreen
import com.plad.app.ui.theme.PladTheme
import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.TermStatus
import com.plad.shared.settings.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1600dp")   // janela alta: tudo cabe sem rolar
class SettingsScreenTest {
    @get:Rule val rule = createComposeRule()

    private val keep = switch("t.keep", false, "Privacidade", "Manter áudio", help = "Guarda o áudio no aparelho.")
    private val hours = slider("t.hours", 4, 1, 8, "Gravação", "Limite da gravação", unit = "h")
    private val mode = choice("t.mode", "a", listOf("a" to "Padrão", "b" to "Alta"), "Gravação", "Qualidade")
    private val key = text("t.key", "", "Conexões", "Chave do Claude", secret = true)
    private val deep = switch("t.deep", true, "Gravação", "Detalhe raro", advanced = true)
    private val next = Setting("t.next", true, "Gravação", "Vibrar", control = Control.Switch, appliesNextRecording = true)
    private val list = listOf(key, hours, mode, deep, next, keep)

    private fun show(store: SettingsStore = MemorySettingsStore(), settings: List<Setting<*>> = list, glossary: com.plad.shared.model.GlossaryRepository? = null) =
        rule.setContent { PladTheme(store) { SettingsScreen(store, {}, settings, glossary) } }

    @Test fun showsEveryGroupOfAllSettings() {
        show(settings = AllSettings.all)
        AllSettings.all.map { it.group }.distinct().forEach { rule.onNodeWithText(it).assertExists() }
    }

    @Test fun emptyListStillRenders() {
        show(settings = emptyList())
        rule.onNodeWithText("Nenhum ajuste por aqui ainda.").assertExists()
    }

    @Test fun groupsGeneratedAndAdvancedFolded() {
        show()
        listOf("Conexões", "Gravação", "Privacidade").forEach { rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithText("Qualidade").assertDoesNotExist()           // grupos começam recolhidos
        rule.onNodeWithText("Gravação").performClick()
        rule.onNodeWithText("Qualidade").assertExists()
        rule.onNodeWithText("Detalhe raro").assertDoesNotExist()
        rule.onNodeWithText("Avançado (1)").performClick()
        rule.onNodeWithText("Detalhe raro").assertExists()
        rule.onNodeWithText("Vale na próxima gravação").assertExists()
    }

    @Test fun searchFindsAcrossGroupsAndShowsNothingFound() {
        show()
        rule.onNodeWithText("Buscar ajuste").performTextInput("áudio")
        rule.onNodeWithText("Manter áudio").assertExists()
        rule.onNodeWithText("Qualidade").assertDoesNotExist()
        rule.onNodeWithText("Buscar ajuste").performTextInput("zzz")
        rule.onNodeWithText("Nada encontrado", substring = true).assertExists()
    }

    @Test fun switchAppliesAtOnceAndResetsPerItem() {
        val store = MemorySettingsStore()
        show(store)
        rule.onNodeWithText("Buscar ajuste").performTextInput("Manter")
        rule.onNodeWithText("Manter áudio").performClick()
        assertTrue(store.get(keep))
        rule.onNodeWithText("Restaurar padrão").performClick()
        assertEquals(false, store.get(keep))
        rule.onNodeWithText("Restaurar padrão").assertDoesNotExist()
    }

    @Test fun choiceChangesValueAndSecretIsMasked() {
        val store = MemorySettingsStore()
        show(store)
        rule.onNodeWithText("Buscar ajuste").performTextInput("Qualidade")
        rule.onNodeWithText("Padrão").performClick()
        rule.onNodeWithText("Alta").performClick()
        assertEquals("b", store.get(mode))
        rule.onNodeWithText("Buscar ajuste").performTextReplacement("Chave")
        rule.onNodeWithContentDescription("Mostrar chave").assertExists()
    }

    @Test fun resetAllAsksFirstThenRestoresDefaults() {
        val store = MemorySettingsStore().also { it.set(hours, 7); it.set(keep, true) }
        show(store)
        rule.onNodeWithText("Restaurar tudo").performClick()
        assertEquals(7, store.get(hours))                              // ainda não: pediu confirmação
        rule.onNodeWithText("Restaurar").performClick()
        assertEquals(4, store.get(hours)); assertEquals(false, store.get(keep))
    }

    @Test fun interactiveTargetsAreAtLeast48dp() {
        show()
        rule.onNodeWithText("Gravação").performClick()
        rule.onNodeWithText("Restaurar tudo").assertHeightIsAtLeast(48.dp)
        rule.onNodeWithText("Avançado (1)").assertHeightIsAtLeast(48.dp)
    }
}
