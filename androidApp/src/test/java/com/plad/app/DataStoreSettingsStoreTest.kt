package com.plad.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.plad.app.settings.DataStoreSettingsStore
import com.plad.shared.settings.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class DataStoreSettingsStoreTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val num = slider("t.num", 10, 1, 20, "Gravação", "Número")
    private val on = switch("t.on", true, "Gravação", "Ligado")
    private val word = choice("t.word", "a", listOf("a" to "A", "b" to "B"), "Gravação", "Palavra")
    // shortcut: o Robolectric não tem AndroidKeyStore, então o teste usa SharedPreferences comuns no lugar das criptografadas; a criptografia real só se confere no aparelho
    private fun plain(n: String = "segredos") = ctx.getSharedPreferences(n, Context.MODE_PRIVATE)
    private val key = text("t.key", "", "Conexões", "Chave", secret = true)

    @Test fun defaultSetAndReset() = runTest {
        val s = DataStoreSettingsStore(ctx, plain())
        assertEquals(10, s.get(num)); assertTrue(s.get(on)); assertEquals("a", s.get(word))
        s.set(num, 15); s.set(on, false); s.set(word, "b")
        assertEquals(15, s.get(num)); assertFalse(s.get(on)); assertEquals("b", s.get(word))
        s.reset(num); assertEquals(10, s.get(num))
    }

    @Test fun persistsAcrossInstances() = runTest {
        fun open(scope: CoroutineScope) = DataStoreSettingsStore(ctx, plain(), name = "persist", scope = scope)
        val s1 = CoroutineScope(Job()); val a = open(s1)
        a.set(num, 7); a.set(key, "sk-segredo-123"); a.flush(); s1.coroutineContext.job.cancelAndJoin()   // um DataStore ativo por arquivo
        val s2 = CoroutineScope(Job()); val b = open(s2)
        assertEquals(7, b.get(num)); assertEquals("sk-segredo-123", b.get(key))
        b.reset(num); b.flush(); s2.coroutineContext.job.cancelAndJoin()
        assertEquals(10, open(CoroutineScope(Job())).get(num))
    }

    @Test fun secretNeverInClearDataStore() = runTest {
        val s = DataStoreSettingsStore(ctx, plain("seg2"), name = "clear")
        s.set(num, 3); s.set(key, "sk-segredo-123"); s.flush()
        val files = File(ctx.filesDir, "datastore").listFiles().orEmpty()
        assertTrue(files.isNotEmpty())
        files.forEach { assertFalse(String(it.readBytes(), Charsets.ISO_8859_1).contains("sk-segredo-123")) }
        assertEquals("sk-segredo-123", ctx.getSharedPreferences("seg2", Context.MODE_PRIVATE).getString("t.key", null))
    }
}
