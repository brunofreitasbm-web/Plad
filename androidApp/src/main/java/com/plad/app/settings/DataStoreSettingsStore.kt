package com.plad.app.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.plad.shared.settings.Control
import com.plad.shared.settings.Setting
import com.plad.shared.settings.SettingsStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/**
 * Valores em Preferences DataStore; ajustes com Control.Text(secret = true) em EncryptedSharedPreferences.
 * Leitura síncrona vem de um cache em memória; a gravação em disco é assíncrona (use [flush] para esperar).
 */
class DataStoreSettingsStore(
    ctx: Context,
    private val secrets: SharedPreferences = encryptedPrefs(ctx),
    name: String = "plad_settings",
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : SettingsStore {
    private val ds = PreferenceDataStoreFactory.create(scope = scope) { ctx.preferencesDataStoreFile(name) }
    private val cache = MutableStateFlow(runBlocking { ds.data.first().asMap().mapKeys { it.key.name } } + secrets.all.orEmpty().filterValues { it != null }.mapValues { it.value!! })

    private fun Setting<*>.isSecret() = (control as? Control.Text)?.secret == true

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> get(s: Setting<T>): T = (cache.value[s.key] as? T) ?: s.default
    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> flow(s: Setting<T>): Flow<T> = cache.map { (it[s.key] as? T) ?: s.default }.distinctUntilChanged()

    override fun <T : Any> set(s: Setting<T>, value: T) {
        cache.update { it + (s.key to value) }
        if (s.isSecret()) secrets.edit().putString(s.key, value as String).apply()
        else write { ds.edit { it[keyOf(s.key, value)] = value } }
    }

    override fun reset(s: Setting<*>) {
        cache.update { it - s.key }
        if (s.isSecret()) secrets.edit().remove(s.key).apply()
        else write { ds.edit { p -> p.asMap().keys.filter { it.name == s.key }.forEach { p.remove(it) } } }
    }

    private var last: Job? = null
    /** Grava em disco na ordem em que os ajustes foram mudados. */
    @Synchronized private fun write(block: suspend () -> Unit) { val prev = last; last = scope.launch { prev?.join(); block() } }

    /** Espera as gravações pendentes no disco (usado nos testes). */
    suspend fun flush() { last?.join() }

    @Suppress("UNCHECKED_CAST")
    private fun keyOf(name: String, v: Any): Preferences.Key<Any> = when (v) {
        is Boolean -> booleanPreferencesKey(name)
        is Int -> intPreferencesKey(name)
        else -> stringPreferencesKey(name)
    } as Preferences.Key<Any>

    companion object {
        fun encryptedPrefs(ctx: Context): SharedPreferences = EncryptedSharedPreferences.create(
            ctx, "plad_secrets", MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }
}
