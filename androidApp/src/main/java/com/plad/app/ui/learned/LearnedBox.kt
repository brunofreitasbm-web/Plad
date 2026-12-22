package com.plad.app.ui.learned

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.TermStatus

@OptIn(ExperimentalLayoutApi::class)
/** Caixa "Aprendido": só existe quando há termos pendentes. Mostra um por vez (Hick) com Confirmar · Editar · Ignorar. */
@Composable
fun LearnedBox(pending: List<GlossaryEntry>, onSave: (GlossaryEntry) -> Unit, modifier: Modifier = Modifier) {
    if (pending.isEmpty()) return
    val e = pending.first()
    var editing by remember { mutableStateOf(false) }
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(start = 18.dp, top = 14.dp, end = 18.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (pending.size == 1) "Aprendi 1 termo novo" else "Aprendi ${pending.size} termos novos",
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { heading() },
            )
            Text(e.term, style = MaterialTheme.typography.titleLarge)
            val meaning = listOfNotNull(e.expansion, e.definition).joinToString(" · ")
            Text(meaning.ifBlank { "Ainda não sei o que significa." }, style = MaterialTheme.typography.bodyMedium)
            e.question?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ onSave(e.copy(status = TermStatus.CONFIRMED, question = null)) }, Modifier.heightIn(min = 48.dp)) { Text("Confirmar") }
                OutlinedButton({ editing = true }, Modifier.heightIn(min = 48.dp)) { Text("Editar") }
                TextButton({ onSave(e.copy(status = TermStatus.IGNORED, question = null)) }, Modifier.heightIn(min = 48.dp)) { Text("Ignorar") }
            }
        }
    }
    if (editing) TermEditDialog(e, { onSave(it); editing = false }, { editing = false })
}

/** Edita um termo; salvar já o confirma. Entrada nula = termo novo. */
@Composable
fun TermEditDialog(entry: GlossaryEntry?, onSave: (GlossaryEntry) -> Unit, onDismiss: () -> Unit) {
    var term by remember { mutableStateOf(entry?.term.orEmpty()) }
    var expansion by remember { mutableStateOf(entry?.expansion.orEmpty()) }
    var definition by remember { mutableStateOf(entry?.definition.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (entry == null) "Novo termo" else "Editar termo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(term, { term = it }, label = { Text("Termo ou sigla") }, singleLine = true)
                OutlinedTextField(expansion, { expansion = it }, label = { Text("Significa") }, singleLine = true)
                OutlinedTextField(definition, { definition = it }, label = { Text("Explicação curta (opcional)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                enabled = term.isNotBlank(), modifier = Modifier.heightIn(min = 48.dp),
                onClick = {
                    val base = entry ?: GlossaryEntry(term = "", confidence = 1.0)
                    onSave(base.copy(term = term.trim(), expansion = expansion.trim().ifBlank { null }, definition = definition.trim().ifBlank { null }, status = TermStatus.CONFIRMED, question = null))
                },
            ) { Text("Salvar") }
        },
        dismissButton = { TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text("Cancelar") } },
    )
}
