package com.plad.shared

import com.plad.shared.settings.*
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsTest {
    @Test fun defaultAndOverrideAndReset() {
        val s = slider("x", 10, 1, 20, "Gravação", "X")
        val store = MemorySettingsStore()
        assertEquals(10, store.get(s))
        store.set(s, 15); assertEquals(15, store.get(s))
        store.reset(s); assertEquals(10, store.get(s))
    }
    @Test fun savedClaudeModelMovesToSuccessor() {
        val m = ConnectionSettings.claudeModel
        val options = (m.control as Control.Choice).options.map { it.first }
        for ((saved, expected) in listOf("claude-opus-5-5" to "claude-opus-5-6", "claude-sonnet-5-5" to "claude-sonnet-5-6", "claude-haiku-5-5" to "claude-haiku-5-5")) {
            val store = MemorySettingsStore().apply { set(m, saved) }
            ConnectionSettings.upgradeClaudeModel(store)
            assertEquals(expected, store.get(m)); assertEquals(true, expected in options)
        }
    }
    @Test fun keysAreUnique() {
        val keys = AllSettings.all.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }
}
