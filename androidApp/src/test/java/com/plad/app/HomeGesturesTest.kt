package com.plad.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.plad.app.recording.RecorderState
import com.plad.app.ui.home.*
import com.plad.app.ui.theme.PladTheme
import com.plad.shared.model.Recording
import com.plad.shared.settings.MemorySettingsStore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class HomeGesturesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val actions = mutableListOf<Pair<Long, RowAction>>()
    private val deleted = mutableListOf<Long>()

    private fun home(recs: List<Recording> = listOf(UiFixtures.ready, UiFixtures.transcribing), swipeRight: String = "pin", swipeLeft: String = "delete", longPress: Boolean = true) {
        rule.setContent {
            PladTheme(MemorySettingsStore()) {
                HomeScreen(
                    recs.map { HomeRow(it) }, emptyList(), RecorderState(), "", {}, {}, {}, {}, {},
                    onAction = { r, a -> actions += r.id to a }, onDelete = { deleted += it.id },
                    swipeRight = swipeRight, swipeLeft = swipeLeft, undoSeconds = 5, longPressMenu = longPress,
                )
            }
        }
    }

    @Test fun swipeRightTogglesPinAndTheCardStays() {
        home()
        rule.onNodeWithTag("rec-1").performTouchInput { swipeRight() }
        rule.waitForIdle()
        assertEquals(listOf(1L to RowAction.PIN), actions)
        rule.onNodeWithText("Reunião com a Acme").assertExists()
    }

    @Test fun swipeLeftHidesTheCardAndUndoRestoresIt() {
        home()
        rule.onNodeWithTag("rec-1").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithText("Reunião com a Acme").assertDoesNotExist()
        rule.onNodeWithText("Gravação apagada").assertExists()
        assertTrue(deleted.isEmpty())
        rule.onNodeWithText("Desfazer").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Reunião com a Acme").assertExists()
        rule.mainClock.advanceTimeBy(10_000)
        assertTrue(deleted.isEmpty())
    }

    @Test fun deletesForRealOnlyWhenTheBarClosesWithoutUndo() {
        home()
        rule.onNodeWithTag("rec-1").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(4_000)
        assertTrue(deleted.isEmpty())
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
        assertEquals(listOf(1L), deleted)
        rule.onNodeWithText("Reunião com a Acme").assertDoesNotExist()
    }

    @Test fun recordingInProgressIsNotDeletedByGesture() {
        home()
        rule.onNodeWithTag("rec-2").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithText("Esta gravação ainda está sendo processada", substring = true).assertExists()
        rule.onNodeWithText("Transcrevendo…").assertExists()
        rule.mainClock.advanceTimeBy(10_000)
        assertTrue(deleted.isEmpty())
    }

    @Test fun swipeSettingNoneDisablesTheGesture() {
        home(swipeRight = "none")
        rule.onNodeWithTag("rec-1").performTouchInput { swipeRight() }
        rule.waitForIdle()
        assertTrue(actions.isEmpty())
    }

    @Test fun longPressOpensTheMenuAndSaveOnlyForReady() {
        home()
        rule.onNodeWithTag("rec-1").performTouchInput { longClick() }
        listOf("Fixar", "Favoritar", "Arquivar", "Salvar", "Apagar").forEach { rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithText("Fixar").performClick()
        assertEquals(listOf(1L to RowAction.PIN), actions)
        rule.onNodeWithTag("rec-2").performTouchInput { longClick() }
        rule.onNodeWithText("Arquivar").assertExists()
        rule.onNodeWithText("Salvar").assertDoesNotExist()
    }

    @Test fun longPressMenuCanBeTurnedOff() {
        home(longPress = false)
        rule.onNodeWithTag("rec-1").performTouchInput { longClick() }
        rule.onNodeWithText("Arquivar").assertDoesNotExist()
    }

    @Test fun starIsA48dpTargetAndToggles() {
        home(listOf(UiFixtures.ready.copy(starred = true), UiFixtures.analyzing.copy(pinned = true)))
        rule.onNodeWithContentDescription("Desfavoritar").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf(1L to RowAction.STAR), actions)
        rule.onNodeWithContentDescription("Fixada").assertExists()
        rule.onNodeWithContentDescription("Favoritar").assertExists()
    }

    @Test fun sameActionsAreExposedToTalkBack() {
        home()
        val card = rule.onAllNodes(SemanticsMatcher("customActions") { it.config.getOrNull(SemanticsActions.CustomActions)?.isNotEmpty() == true }).onFirst()
        val labels = card.fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
        assertEquals(listOf("Fixar", "Favoritar", "Arquivar", "Salvar", "Apagar"), labels)
        card.fetchSemanticsNode().config[SemanticsActions.CustomActions][0].action()
        assertEquals(listOf(1L to RowAction.PIN), actions)
    }

    @Test fun saveSheetOffersTheThreeFormatsAndWarnsAboutInternalAnalysis() {
        home()
        rule.onNodeWithTag("rec-1").performTouchInput { longClick() }
        rule.onNodeWithText("Salvar").performClick()
        listOf("Salvar como", "PDF", "Word", "Markdown").forEach { rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithText("inclui a análise interna", substring = true).assertExists()
    }

    @Test fun filterChipsOnlyWhenGiven() {
        rule.setContent {
            PladTheme(MemorySettingsStore()) {
                HomeScreen(emptyList(), emptyList(), RecorderState(), "", {}, {}, {}, {}, {}, filters = listOf(HomeFilter.ALL, HomeFilter.ARCHIVED))
            }
        }
        rule.onNodeWithText("Todas").assertExists(); rule.onNodeWithText("Arquivadas").assertExists(); rule.onNodeWithText("Favoritas").assertDoesNotExist()
    }
}
