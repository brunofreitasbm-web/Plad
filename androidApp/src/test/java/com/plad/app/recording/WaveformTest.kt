package com.plad.app.recording

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsDisplayed
import com.plad.app.ui.recording.LevelBuffer
import com.plad.app.ui.recording.RecordingScreen
import com.plad.app.ui.recording.Waveform
import com.plad.app.ui.theme.PladTheme
import com.plad.shared.settings.MemorySettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WaveformTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val store = MemorySettingsStore()

    @Test fun bufferScrollsOldestOut() {
        val b = LevelBuffer(3)
        assertContentEquals(floatArrayOf(0f, 0f, 0f), b.ordered())
        b.push(0.1f); b.push(0.2f); b.push(0.3f); b.push(0.4f)
        assertContentEquals(floatArrayOf(0.2f, 0.3f, 0.4f), b.ordered())
        b.push(5f); assertEquals(1f, b.ordered().last())
        b.clear(); assertContentEquals(floatArrayOf(0f, 0f, 0f), b.ordered())
    }

    @Test fun waveformRendersInAllModes() {
        val level = MutableStateFlow(0.5f)
        var paused by androidx.compose.runtime.mutableStateOf(false)
        var silenced by androidx.compose.runtime.mutableStateOf(false)
        var reduced by androidx.compose.runtime.mutableStateOf(false)
        rule.setContent { PladTheme(store) { Waveform(level, paused, silenced, reduceMotion = reduced) } }
        rule.onRoot().assertIsDisplayed()
        paused = true; rule.waitForIdle()
        silenced = true; rule.waitForIdle()
        paused = false; silenced = false; reduced = true; rule.waitForIdle()
        rule.onRoot().assertIsDisplayed()
    }

    @Test fun screenTurnsWatchingOnWhileVisibleAndOffOnDispose() {
        val calls = mutableListOf<Boolean>()
        var show by androidx.compose.runtime.mutableStateOf(true)
        rule.setContent { PladTheme(store) { if (show) RecordingScreen(RecorderState(recording = true), {}, {}, onWatching = { calls += it }) } }
        rule.waitForIdle()
        assertTrue(calls.contains(true), "ligou: $calls")
        show = false; rule.waitForIdle()
        assertEquals(false, calls.last())
    }

    @Test fun screenWithoutWaveformNeverWatches() {
        val calls = mutableListOf<Boolean>()
        rule.setContent { PladTheme(store) { RecordingScreen(RecorderState(recording = true), {}, {}, waveform = false, onWatching = { calls += it }) } }
        rule.waitForIdle()
        assertTrue(calls.none { it })
    }
}
