package com.plad.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.plad.app.ui.SpeechWave
import com.plad.app.ui.theme.pladBrand
import com.plad.shared.model.GlossaryRepository
import com.plad.shared.settings.*

private const val ANALYSIS = "Análise"

@Suppress("UNCHECKED_CAST")
private fun Setting<*>.any() = this as Setting<Any>

private fun Setting<*>.matches(q: String) = listOf(label, help, group).any { it.contains(q, ignoreCase = true) }

/**
 * Tela gerada a partir da lista de ajustes: um cartão por grupo, itens avançados dobrados,
 * busca no topo, aplicação imediata. Funciona com lista vazia ou parcial.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    store: SettingsStore,
    onBack: () -> Unit,
    settings: List<Setting<*>> = AllSettings.all,
    glossary: GlossaryRepository? = null,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var confirmReset by remember { mutableStateOf(false) }
    var resetDone by remember { mutableStateOf(false) }
    val q = query.trim()
    val found = if (q.isEmpty()) settings else settings.filter { it.matches(q) }
    // O vocabulário mora em "Análise com IA"; o grupo existe mesmo que ninguém tenha registrado ajustes nele.
    val groups = found.groupBy { it.group }.toMutableMap().also { g ->
        if (glossary != null && (q.isEmpty() || "vocabulário glossário termos siglas".contains(q, true)) && g.keys.none { it.startsWith(ANALYSIS) }) g[ANALYSIS] = emptyList()
    }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    val advancedOpen = remember { mutableStateMapOf<String, Boolean>() }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Ajustes") },
            navigationIcon = { IconButton(onBack, Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } },
        )
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Buscar ajuste") },
                    placeholder = { Text("Ex.: tela apagada, WhatsApp") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = { if (q.isNotEmpty()) IconButton({ query = "" }, Modifier.size(48.dp)) { Icon(Icons.Default.Clear, "Limpar busca") } },
                )
            }
            if (groups.isEmpty()) item {
                Text(
                    if (q.isEmpty()) "Nenhum ajuste por aqui ainda." else "Nada encontrado para \"$q\".",
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(groups.entries.toList(), key = { it.key }) { (name, items) ->
                val open = q.isNotEmpty() || expanded[name] == true
                val normal = items.filterNot { it.advanced }
                val advanced = items.filter { it.advanced }
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                .clickable(onClickLabel = if (open) "Recolher $name" else "Abrir $name") { expanded[name] = !open }
                                .padding(horizontal = 16.dp).semantics { heading() },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
                        }
                        if (open) Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            normal.forEach { SettingRow(it, store) }
                            if (glossary != null && name.startsWith(ANALYSIS)) VocabularySection(glossary)
                            if (advanced.isNotEmpty()) {
                                val adv = q.isNotEmpty() || advancedOpen[name] == true
                                TextButton({ advancedOpen[name] = !adv }, Modifier.heightIn(min = 48.dp)) { Text(if (adv) "Esconder avançado" else "Avançado (${advanced.size})") }
                                if (adv) advanced.forEach { SettingRow(it, store) }
                            }
                        }
                    }
                }
            }
            if (settings.isNotEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    extra()
                    OutlinedButton({ confirmReset = true }, Modifier.heightIn(min = 48.dp)) { Text("Restaurar tudo") }
                    if (resetDone) Text("Pronto, tudo voltou ao padrão.", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Restaurar tudo?") },
        text = { Text("Todos os ajustes voltam ao padrão. Suas chaves de API também serão apagadas.") },
        confirmButton = { TextButton({ settings.forEach(store::reset); confirmReset = false; resetDone = true }, Modifier.heightIn(min = 48.dp)) { Text("Restaurar") } },
        dismissButton = { TextButton({ confirmReset = false }, Modifier.heightIn(min = 48.dp)) { Text("Cancelar") } },
    )
}

@Composable
fun SettingRow(setting: Setting<*>, store: SettingsStore) {
    val s = setting.any()
    val value by store.flow(s).collectAsState(store.get(s))
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        when (val c = s.control) {
            Control.Switch -> Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(value as Boolean, role = Role.Switch) { store.set(s, it) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label(s, Modifier.weight(1f)); Switch(value as Boolean, null)
            }
            is Control.Slider -> {
                var drag by remember(value) { mutableFloatStateOf((value as Int).toFloat()) }
                val shown = drag.toInt()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label(s, Modifier.weight(1f))
                    Text("$shown${c.unit.let { if (it.isEmpty() || it == "%") it else " $it" }}", style = MaterialTheme.typography.titleSmall)
                }
                Slider(
                    drag, { drag = it }, Modifier.heightIn(min = 48.dp).semantics { stateDescription = "$shown ${c.unit}" },
                    valueRange = c.min.toFloat()..c.max.toFloat(), steps = ((c.max - c.min) / c.step - 1).coerceAtLeast(0),
                    onValueChangeFinished = { store.set(s, snap(drag, c)) },
                )
            }
            is Control.Choice -> if (s.key == AppearanceSettings.accent.key) PalettePicker(s, c, value) { store.set(s, it) } else {
                var open by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Label(s, Modifier.weight(1f))
                    Box {
                        OutlinedButton({ open = true }, Modifier.heightIn(min = 48.dp)) {
                            Text(c.options.firstOrNull { it.first == value }?.second ?: value.toString()); Icon(Icons.Default.ArrowDropDown, null)
                        }
                        DropdownMenu(open, { open = false }) {
                            c.options.forEach { (v, label) -> DropdownMenuItem({ Text(label) }, { store.set(s, v); open = false }, Modifier.heightIn(min = 48.dp)) }
                        }
                    }
                }
            }
            is Control.Text -> {
                var text by remember(value) { mutableStateOf(value as String) }
                var show by remember { mutableStateOf(false) }
                Label(s, Modifier.fillMaxWidth())
                OutlinedTextField(
                    text, { text = it; store.set(s, it) }, Modifier.fillMaxWidth().padding(top = 4.dp),
                    label = { Text(s.label) }, singleLine = !c.multiline, minLines = if (c.multiline) 3 else 1,
                    visualTransformation = if (c.secret && !show) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = if (c.secret) KeyboardType.Password else KeyboardType.Text),
                    trailingIcon = if (!c.secret) null else ({
                        IconButton({ show = !show }, Modifier.size(48.dp)) { Icon(if (show) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (show) "Esconder chave" else "Mostrar chave") }
                    }),
                    supportingText = if (c.secret) ({ Text("Guardada com segurança neste aparelho.") }) else null,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (s.appliesNextRecording) Text("Vale na próxima gravação", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Spacer(Modifier.weight(1f))
            if (value != s.default) TextButton({ store.reset(s) }, Modifier.heightIn(min = 48.dp)) { Text("Restaurar padrão") }
        }
    }
}

/** As quatro paletas à vista, cada uma pintada com as próprias cores (na versão clara ou escura que está valendo). */
@Composable
private fun PalettePicker(s: Setting<Any>, c: Control.Choice, value: Any, onPick: (Any) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    Label(s, Modifier.fillMaxWidth())
    Column(Modifier.padding(top = 8.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        c.options.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (key, name) ->
                    val b = pladBrand(key, dark)
                    val on = key == value
                    Column(
                        Modifier.weight(1f).clip(MaterialTheme.shapes.large).background(b.surface)
                            .border(if (on) 3.dp else 1.dp, if (on) scheme.onSurface else b.wave.copy(alpha = 0.35f), MaterialTheme.shapes.large)
                            .selectable(on, role = Role.RadioButton) { onPick(key) }.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(Modifier.height(32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SpeechWave(paletteWave, b.wave, Modifier.weight(1f).fillMaxHeight())
                            Box(Modifier.size(28.dp).background(b.action, CircleShape), contentAlignment = Alignment.Center) {
                                if (on) Icon(Icons.Default.Check, null, Modifier.size(20.dp), tint = b.onAction)
                            }
                        }
                        Text(name, style = MaterialTheme.typography.titleMedium, color = b.on)
                    }
                }
            }
        }
    }
}

private val paletteWave = listOf(.3f, .6f, .45f, .9f, .55f, .75f, 1f, .5f, .7f, .35f, .55f, .25f)

private fun snap(v: Float, c: Control.Slider): Int = (c.min + Math.round((v - c.min) / c.step) * c.step).coerceIn(c.min, c.max)

@Composable
private fun Label(s: Setting<*>, modifier: Modifier) = Column(modifier.padding(end = 8.dp)) {
    Text(s.label, style = MaterialTheme.typography.bodyLarge)
    if (s.help.isNotBlank()) Text(s.help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
