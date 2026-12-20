package com.plad.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.plad.app.recording.RecorderState
import com.plad.app.ui.*
import com.plad.app.ui.learned.LearnedBox
import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.Recording
import com.plad.shared.model.RecordingRepository
import com.plad.shared.model.Status

/** Uma linha da lista: a gravação, o insight principal, a contagem e, na busca, o trecho encontrado. */
data class HomeRow(val rec: Recording, val insight: String? = null, val risks: Int = 0, val pendings: Int = 0, val snippet: String? = null)

private val homeCache = java.util.concurrent.ConcurrentHashMap<Pair<Long, Long?>, HomeRow>()

/** Monta as linhas: insight principal e contagens das prontas; com busca, o trecho encontrado. */
suspend fun homeRows(repo: RecordingRepository, recs: List<Recording>, query: String, cache: MutableMap<Pair<Long, Long?>, HomeRow> = homeCache): List<HomeRow> {
    val q = query.trim()
    if (q.isEmpty()) {
        cache.keys.retainAll { (id, _) -> recs.any { it.id == id } }
        return recs.map { r ->
            if (r.status != Status.READY) return@map HomeRow(r)
            // o relatório de uma gravação pronta só muda quando readyAt muda: não decodifica o JSON de novo a cada emissão
            cache.getOrPut(r.id to r.readyAt) {
                val a = repo.report(r.id)
                HomeRow(r, a?.analise?.insights?.firstOrNull()?.texto ?: a?.resumo?.takeIf { it.isNotBlank() }, a?.analise?.riscos?.size ?: 0, a?.analise?.pendencias?.size ?: 0)
            }.copy(rec = r)
        }
    }
    val byId = recs.associateBy { it.id }
    return repo.search(q).distinctBy { it.recordingId }.mapNotNull { h -> byId[h.recordingId]?.let { HomeRow(it, snippet = h.snippet) } }
}

@Composable
fun HomeScreen(
    rows: List<HomeRow>,
    pending: List<GlossaryEntry>,
    recorder: RecorderState,
    query: String,
    onQuery: (String) -> Unit,
    onOpen: (Long) -> Unit,
    onRecord: () -> Unit,
    onSettings: () -> Unit,
    onSaveTerm: (GlossaryEntry) -> Unit,
) {
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 128.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        query, onQuery, Modifier.weight(1f), singleLine = true,
                        placeholder = { Text("Buscar nas conversas") }, leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = { if (query.isNotEmpty()) IconButton({ onQuery("") }, Modifier.size(48.dp)) { Icon(Icons.Default.Clear, "Limpar busca") } },
                    )
                    IconButton(onSettings, Modifier.size(48.dp)) { Icon(Icons.Default.Settings, "Ajustes") }
                }
            }
            if (query.isBlank() && pending.isNotEmpty()) item { LearnedBox(pending, onSaveTerm) }
            if (rows.isEmpty()) item {
                Text(
                    if (query.isBlank()) "Nenhuma gravação ainda. Toque no botão abaixo e eu cuido do resto." else "Não achei nada para \"$query\".",
                    Modifier.padding(top = 24.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(rows, key = { it.rec.id }) { RecordingCard(it, onOpen) }
        }
        LargeFloatingActionButton(
            onClick = onRecord,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp).size(72.dp)
                .semantics { contentDescription = if (recorder.recording) "Gravando. Voltar para a gravação" else "Gravar" },
            shape = CircleShape, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
        ) { Icon(if (recorder.recording) Icons.Default.GraphicEq else Icons.Default.Mic, null, Modifier.size(32.dp)) }
    }
}

@Composable
private fun RecordingCard(row: HomeRow, onOpen: (Long) -> Unit) {
    val r = row.rec
    val ready = r.status == Status.READY
    Card(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Abrir relatório") { onOpen(r.id) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(recordingTitle(r), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(dateLabel(r.startedAt), r.durationMs.takeIf { it > 0 }?.let(::durationLabel)).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when {
                row.snippet != null -> Text(row.snippet, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                ready -> {
                    Text(row.insight ?: "Sem conteúdo para analisar.", style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    val counts = listOfNotNull(
                        row.risks.takeIf { it > 0 }?.let { if (it == 1) "1 risco" else "$it riscos" },
                        row.pendings.takeIf { it > 0 }?.let { if (it == 1) "1 pendência" else "$it pendências" },
                    )
                    if (counts.isNotEmpty()) Text(counts.joinToString(" · "), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                r.status == Status.ERROR -> Text(statusLabel(r.status), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                else -> {
                    Text(statusLabel(r.status), style = MaterialTheme.typography.bodyMedium)
                    val step = stepOf(r.status)
                    LinearProgressIndicator(
                        progress = { step / 4f }, Modifier.fillMaxWidth().semantics { stateDescription = "Etapa $step de 4" },
                    )
                    Text("Gravado · Transcrito · Análise · Pronto", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
