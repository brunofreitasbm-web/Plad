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
    @Test fun keysAreUnique() {
        val keys = AllSettings.all.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }
}
