package com.plad.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.plad.app.recording.RecorderState
import com.plad.app.ui.home.*
import com.plad.app.ui.keyMinutes
import com.plad.app.ui.pinPositions
import com.plad.app.ui.recording.RecordingScreen
import com.plad.app.ui.report.ReportScreen
import com.plad.app.ui.settings.SettingsScreen
import com.plad.app.ui.speechLevels
import com.plad.app.ui.theme.*
import com.plad.shared.model.*
import com.plad.shared.settings.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** O visual "Onda": paletas, desenho da conversa, busca recolhida. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class OndaTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val keys = (AppearanceSettings.accent.control as Control.Choice).options.map { it.first }

    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @Test fun everyPaletteIsReadableInLightAndDark() {
        assertEquals(4, keys.size)
        for (k in keys) for (dark in listOf(false, true)) {
            val c = pladColors(k, dark); val b = pladBrand(k, dark)
            val pairs = mapOf(
                "texto/fundo" to (c.onBackground to c.background), "suave/fundo" to (c.onSurfaceVariant to c.background),
                "suave/cartão" to (c.onSurfaceVariant to c.surfaceContainer), "primária/fundo" to (c.primary to c.background),
                "primária/cartão" to (c.primary to c.surfaceContainerLow), "primária/container" to (c.primary to c.primaryContainer),
                "sobre primária" to (c.onPrimary to c.primary), "sobre container" to (c.onPrimaryContainer to c.primaryContainer),
                "marca" to (b.on to b.surface), "marca suave" to (b.onSoft to b.surface), "marca funda" to (b.on to b.deep), "ação" to (b.onAction to b.action),
            )
            pairs.forEach { (n, p) -> contrast(p.first, p.second).let { assertTrue(it >= 4.5f, "$k escuro=$dark $n: $it") } }
            // gráficos: 3:1
            contrast(c.tertiary, c.surfaceContainerLow).let { assertTrue(it >= 3f, "$k escuro=$dark etapa: $it") }
            listOf(b.action, b.wave).forEach { g -> contrast(g, b.surface).let { assertTrue(it >= 3f, "$k escuro=$dark gráfico: $it") } }
        }
    }

    @Test fun waveFollowsWhereSpeechHappened() {
        val seg = listOf(Segment(1, "A", 0, 10_000, "um dois três quatro"), Segment(1, "B", 50_000, 60_000, "um dois"))
        val w = speechLevels(seg, 100_000, bars = 10)
        assertEquals(1f, w[0]); assertEquals(0f, w[3]); assertEquals(0.5f, w[5], 0.01f); assertEquals(0f, w[9])
        assertTrue(speechLevels(emptyList(), 100_000).isEmpty())
        assertTrue(speechLevels(listOf(Segment(1, "A", 0, 0, "")), 0).isEmpty())
    }

    @Test fun pinsComeFromTheAnalysisWithoutRepeats() {
        val m = keyMinutes(UiFixtures.report)
        assertEquals(m.distinct(), m); assertTrue(12 in m && 44 in m && 50 !in m)   // recomendação não conta
        assertEquals(listOf(0.5f), pinPositions(listOf(5, 99), 600_000))
        assertTrue(pinPositions(listOf(5), 0).isEmpty())
    }

    @Test fun onlyTheHeroReadsTheTranscript() = runBlocking {
        val asked = mutableListOf<Long>()
        val repo = object : RecordingRepository by FakeRecordings() {
            override suspend fun segments(recordingId: Long): List<Segment> { asked += recordingId; return UiFixtures.segments }
            override suspend fun report(recordingId: Long) = UiFixtures.report
        }
        val recs = listOf(UiFixtures.analyzing, UiFixtures.ready, UiFixtures.ready.copy(id = 9))
        val cache = mutableMapOf<Pair<Long, Long?>, HomeRow>()
        homeRows(repo, recs, "", cache)
        val rows = homeRows(repo, recs, "", cache)
        assertEquals(listOf(1L), asked)
        assertTrue(rows[1].wave.isNotEmpty() && rows[2].wave.isEmpty())
    }

    @Test fun searchOpensFromTheIconAndCloses() {
        val typed = mutableListOf<String>()
        rule.setContent { PladTheme(MemorySettingsStore()) { HomeScreen(emptyList(), emptyList(), RecorderState(), "", { typed += it }, {}, {}, {}, {}) } }
        rule.onNodeWithText("Conversas").assertExists()
        rule.onNodeWithContentDescription("Buscar nas conversas").performClick()
        rule.onNodeWithText("Buscar nas conversas").performTextInput("CPL")
        assertEquals("CPL", typed.last())
        rule.onNodeWithContentDescription("Fechar busca").performClick()
        assertEquals("", typed.last())
        rule.onNodeWithText("Conversas").assertExists()
    }

    @Test fun palettePickerSavesTheChoice() {
        val store = MemorySettingsStore()
        rule.setContent { PladTheme(store) { SettingsScreen(store, {}, listOf(AppearanceSettings.accent)) } }
        rule.onNodeWithText("Aparência").performClick()
        listOf("Névoa", "Papel", "Sálvia", "Grafite").forEach { rule.onNodeWithText(it).assertExists() }
        rule.onNodeWithText("Névoa").assertIsSelected()
        rule.onNodeWithText("Papel").performClick()
        assertEquals("teal", store.get(AppearanceSettings.accent))
        rule.onNodeWithText("Papel").assertIsSelected()
    }

    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun stopStaysOnScreenOnASmallPhoneWithHugeText() {
        val store = MemorySettingsStore().apply { set(AppearanceSettings.textScale, 200) }
        rule.setContent { PladTheme(store) { RecordingScreen(RecorderState(recording = true, elapsedMs = 3_725_000, silenced = true), {}, {}) } }
        rule.onNodeWithText("Marcar este momento").performClick()
        rule.onNodeWithText("Parar").assertIsDisplayed()
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val stop = rule.onNodeWithText("Parar").fetchSemanticsNode().boundsInRoot
        assertTrue(stop.bottom <= root.bottom && stop.height >= 48f * 2, "$stop em $root")
        shot("onda-pequena-texto-grande")
    }

    /** Capturas das quatro paletas, claro e escuro, em build/screens (para conferir a olho). */
    @Test fun paletteScreens() {
        val store = MemorySettingsStore()
        val segs = (0 until 170).map { i -> val s = i * 31_000L; Segment(1, if (i % 3 == 0) "Bruno" else "Marta", s, s + 24_000, "palavra ".repeat(4 + (abs(sin(i * 0.7) * sin(i * 0.13)) * 60).toInt())) }
        val rows = runBlocking {
            homeRows(object : RecordingRepository by FakeRecordings() { override suspend fun segments(recordingId: Long) = segs }, FakeRecordings().all.value, "", mutableMapOf())
        }
        var screen by mutableStateOf("inicio")
        val level = MutableStateFlow(0.4f)
        rule.setContent {
            PladTheme(store) {
                androidx.compose.material3.Surface {
                    when (screen) {
                        "inicio" -> HomeScreen(rows, listOf(GlossaryEntry(1, "CPL", expansion = "custo por lead")), RecorderState(), "", {}, {}, {}, {}, {})
                        "gravando" -> RecordingScreen(RecorderState(recording = true, elapsedMs = 3_725_000), {}, {}, levels = level, onWatching = {})
                        "relatorio" -> ReportScreen(UiFixtures.ready, UiFixtures.report, segs, 5, { "" }, { "" }, { _, _, _ -> }, {})
                        else -> SettingsScreen(store, {}, listOf(AppearanceSettings.theme, AppearanceSettings.accent))
                    }
                }
            }
        }
        for (s in listOf("inicio", "gravando", "relatorio", "ajustes")) {
            screen = s
            rule.waitForIdle()
            if (s == "ajustes") rule.onNodeWithText("Aparência").performClick()
            if (s == "gravando") repeat(45) { i ->
                level.value = (0.2f + 0.8f * abs(sin(i * 0.5f) * sin(i * 0.17f)))
                if (i == 20) rule.onNodeWithText("Marcar este momento").performClick()
                rule.mainClock.advanceTimeBy(100)
            }
            for (k in keys) for (t in listOf("light", "dark")) {
                store.set(AppearanceSettings.accent, k); store.set(AppearanceSettings.theme, t)
                shot("onda-$s-$k-$t")
            }
        }
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        val v = rule.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        File("build/screens").mkdirs()
        File("build/screens/$name.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
