package com.plad.shared.settings

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

sealed interface Control {
    data object Switch : Control
    data class Slider(val min: Int, val max: Int, val step: Int = 1, val unit: String = "") : Control
    data class Choice(val options: List<Pair<String, String>>) : Control   // valor -> rótulo
    data class Text(val multiline: Boolean = false, val secret: Boolean = false) : Control
}

/** Todo número, prazo, limite ou texto combinado com o usuário é um Setting; o código só guarda o padrão. */
data class Setting<T : Any>(
    val key: String,
    val default: T,
    val group: String,            // "Conexões" | "Gravação" | "Modo chamadas" | "Análise" | "WhatsApp" | "Privacidade" | "Aparência" | "Dados"
    val label: String,
    val help: String = "",
    val control: Control,
    val advanced: Boolean = false,
    val appliesNextRecording: Boolean = false,
)

fun switch(key: String, default: Boolean, group: String, label: String, help: String = "", advanced: Boolean = false) =
    Setting(key, default, group, label, help, Control.Switch, advanced)
fun slider(key: String, default: Int, min: Int, max: Int, group: String, label: String, unit: String = "", step: Int = 1, help: String = "", advanced: Boolean = false) =
    Setting(key, default, group, label, help, Control.Slider(min, max, step, unit), advanced)
fun choice(key: String, default: String, options: List<Pair<String, String>>, group: String, label: String, help: String = "", advanced: Boolean = false) =
    Setting(key, default, group, label, help, Control.Choice(options), advanced)
fun text(key: String, default: String, group: String, label: String, help: String = "", multiline: Boolean = false, secret: Boolean = false, advanced: Boolean = false) =
    Setting(key, default, group, label, help, Control.Text(multiline, secret), advanced)

/** Valores aceitos: Boolean, Int, String. Segredos (chaves de API) ficam em armazenamento criptografado na implementação Android. */
interface SettingsStore {
    fun <T : Any> get(s: Setting<T>): T
    fun <T : Any> set(s: Setting<T>, value: T)
    fun <T : Any> flow(s: Setting<T>): Flow<T>
    fun reset(s: Setting<*>)
}

class MemorySettingsStore : SettingsStore {
    private val values = MutableStateFlow<Map<String, Any>>(emptyMap())
    @Suppress("UNCHECKED_CAST") override fun <T : Any> get(s: Setting<T>): T = (values.value[s.key] as? T) ?: s.default
    override fun <T : Any> set(s: Setting<T>, value: T) { values.value = values.value + (s.key to value) }
    @Suppress("UNCHECKED_CAST") override fun <T : Any> flow(s: Setting<T>): Flow<T> = values.map { (it[s.key] as? T) ?: s.default }
    override fun reset(s: Setting<*>) { values.value = values.value - s.key }
}
