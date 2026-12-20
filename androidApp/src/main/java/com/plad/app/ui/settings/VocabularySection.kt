package com.plad.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.plad.app.ui.learned.TermEditDialog
import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.GlossaryRepository
import com.plad.shared.model.TermStatus
import kotlinx.coroutines.launch

/** Lista do que o Plad aprendeu, com busca e edição manual. Tocar abre a edição. */
@Composable
fun VocabularySection(glossary: GlossaryRepository) {
    var query by remember { mutableStateOf("") }
    var version by remember { mutableIntStateOf(0) }
    var terms by remember { mutableStateOf(emptyList<GlossaryEntry>()) }
    var editing by remember { mutableStateOf<GlossaryEntry?>(null) }
    var adding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(query, version) {
        // shortcut: sem paginação; o vocabulário de uma pessoa cabe numa lista. Trocar por Paging se passar de alguns milhares.
        terms = if (query.isBlank()) (glossary.byStatus(TermStatus.CONFIRMED) + glossary.byStatus(TermStatus.SUGGESTED)).sortedBy { it.term.lowercase() }
        else glossary.find(query.trim(), 50).filter { it.status != TermStatus.IGNORED }
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Vocabulário", style = MaterialTheme.typography.titleSmall)
        Text("Siglas e termos que o Plad aprendeu com você. Os confirmados ajudam a transcrever melhor.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Buscar termo") })
        if (terms.isEmpty()) Text(if (query.isBlank()) "Ainda não aprendi nenhum termo." else "Nenhum termo encontrado.", style = MaterialTheme.typography.bodyMedium)
        terms.forEach { t ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClickLabel = "Editar ${t.term}") { editing = t }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.term, style = MaterialTheme.typography.bodyLarge)
                    Text(listOfNotNull(t.expansion, t.definition).joinToString(" · ").ifBlank { "Sem definição" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (t.status == TermStatus.SUGGESTED) Text("Novo", style = MaterialTheme.typography.labelMedium)
            }
        }
        TextButton({ adding = true }, Modifier.heightIn(min = 48.dp)) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Adicionar termo") }
    }
    if (adding || editing != null) TermEditDialog(
        editing, onDismiss = { adding = false; editing = null },
        onSave = { e -> scope.launch { glossary.upsert(e); version++ }; adding = false; editing = null },
    )
}
