package com.plad.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.plad.app.export.SaveFormat
import com.plad.app.recording.RecorderState
import com.plad.app.ui.*
import com.plad.app.ui.learned.LearnedBox
import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.Recording
import com.plad.shared.model.RecordingRepository
import com.plad.shared.model.Status
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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
            }.let { it.copy(rec = r, insight = it.insight?.let { t -> com.plad.shared.model.SpeakerNames.apply(t, r.speakerNames) }) }
        }
    }
    val byId = recs.associateBy { it.id }
    return repo.search(q).distinctBy { it.recordingId }.mapNotNull { h -> byId[h.recordingId]?.let { HomeRow(it, snippet = h.snippet) } }
}

@OptIn(ExperimentalMaterial3Api::class)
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
    filters: List<HomeFilter> = emptyList(),
    filter: HomeFilter = HomeFilter.ALL,
    onFilter: (HomeFilter) -> Unit = {},
    onAction: (Recording, RowAction) -> Unit = { _, _ -> },     // fixar, favoritar, arquivar
    onSave: (Recording, SaveFormat) -> Unit = { _, _ -> },
    onDelete: (Recording) -> Unit = {},                          // só depois que a barra "Desfazer" fecha
    swipeRight: String = "pin",
    swipeLeft: String = "delete",
    undoSeconds: Int = 5,
    longPressMenu: Boolean = true,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var hidden by remember { mutableStateOf(emptySet<Long>()) }          // apagadas esperando o "Desfazer"
    var saving by remember { mutableStateOf<Recording?>(null) }
    var epoch by remember { mutableIntStateOf(0) }                       // zera o estado do gesto de quem volta do "Desfazer"
    val commit by rememberUpdatedState(onDelete)
    val seconds by rememberUpdatedState(undoSeconds)
    val visible = rows.filter { it.rec.id !in hidden }

    fun delete(r: Recording) {
        if (!canDeleteByGesture(r.status)) {
            scope.launch { snackbar.showSnackbar("Esta gravação ainda está sendo processada. Espere terminar para apagar.") }
            return
        }
        hidden = hidden + r.id
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            var undone = false
            try {
                undone = withTimeoutOrNull(seconds * 1000L) {
                    snackbar.showSnackbar("Gravação apagada", "Desfazer", duration = SnackbarDuration.Indefinite)
                } == SnackbarResult.ActionPerformed
            } finally {
                if (undone) { hidden = hidden - r.id; epoch++ } else commit(r)   // fechou sem desfazer (ou saiu da tela): apaga de verdade
            }
        }
    }
    fun act(r: Recording, a: RowAction) = when (a) {
        RowAction.DELETE -> delete(r)
        RowAction.SAVE -> saving = r
        else -> onAction(r, a)
    }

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
            if (query.isBlank() && filters.isNotEmpty()) item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    filters.forEach { f -> FilterChip(f == filter, { onFilter(f) }, { Text(f.label) }, Modifier.heightIn(min = 48.dp)) }
                }
            }
            if (query.isBlank() && pending.isNotEmpty()) item { LearnedBox(pending, onSaveTerm) }
            if (visible.isEmpty()) item {
                Text(
                    when {
                        query.isNotBlank() -> "Não achei nada para \"$query\"."
                        filter == HomeFilter.ARCHIVED -> "Nenhuma gravação arquivada."
                        filter == HomeFilter.STARRED -> "Nenhuma gravação favorita."
                        else -> "Nenhuma gravação ainda. Toque no botão abaixo e eu cuido do resto."
                    },
                    Modifier.padding(top = 24.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(visible, key = { it.rec.id }) { row ->
                key(epoch) { SwipeRecordingCard(row, onOpen, swipeAction(swipeRight), swipeAction(swipeLeft), longPressMenu, ::act) }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 112.dp))
        LargeFloatingActionButton(
            onClick = onRecord,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp).size(72.dp)
                .semantics { contentDescription = if (recorder.recording) "Gravando. Voltar para a gravação" else "Gravar" },
            shape = CircleShape, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
        ) { Icon(if (recorder.recording) Icons.Default.GraphicEq else Icons.Default.Mic, null, Modifier.size(32.dp)) }
    }
    saving?.let { r -> SaveSheet({ saving = null }) { f -> saving = null; onSave(r, f) } }
}

/** Folha "Salvar como": o arquivo é o relatório completo, com a análise interna. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SaveSheet(onDismiss: () -> Unit, onPick: (SaveFormat) -> Unit) {
    ModalBottomSheet(onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Salvar como", style = MaterialTheme.typography.titleLarge)
            SaveFormat.entries.forEach { f ->
                TextButton({ onPick(f) }, Modifier.fillMaxWidth().heightIn(min = 56.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(f.label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
                }
            }
            Text(
                "O arquivo é o relatório completo e inclui a análise interna (riscos, pendências, recomendações). Não é a versão para participantes.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun RowAction.icon() = when (this) {
    RowAction.PIN -> Icons.Default.PushPin
    RowAction.STAR -> Icons.Default.Star
    RowAction.ARCHIVE -> Icons.Default.Archive
    RowAction.SAVE -> Icons.Default.Download
    RowAction.DELETE -> Icons.Default.Delete
}

/** Cartão dentro do deslizar: cada direção dispara a ação do ajuste; só apagar tira o cartão (o resto volta ao lugar). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeRecordingCard(row: HomeRow, onOpen: (Long) -> Unit, right: RowAction?, left: RowAction?, longPressMenu: Boolean, onAction: (Recording, RowAction) -> Unit) {
    val r = row.rec
    val current by rememberUpdatedState(Triple(r, right to left, onAction))
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        val (rec, dirs, act) = current
        val a = when (v) { SwipeToDismissBoxValue.StartToEnd -> dirs.first; SwipeToDismissBoxValue.EndToStart -> dirs.second; else -> null }
        if (a != null) act(rec, a)
        a == RowAction.DELETE && canDeleteByGesture(rec.status)   // só apagar deixa o cartão sair; o resto volta ao lugar
    })
    SwipeToDismissBox(
        state, modifier = Modifier.testTag("rec-${r.id}"),
        enableDismissFromStartToEnd = right != null, enableDismissFromEndToStart = left != null,
        backgroundContent = {
            val dir = state.dismissDirection
            val a = when (dir) { SwipeToDismissBoxValue.StartToEnd -> right; SwipeToDismissBoxValue.EndToStart -> left; else -> null }
            val bg = when (a) {
                RowAction.DELETE -> MaterialTheme.colorScheme.errorContainer
                null -> Color.Transparent
                else -> MaterialTheme.colorScheme.primaryContainer
            }
            Box(
                Modifier.fillMaxSize().background(bg, CardDefaults.shape).padding(horizontal = 24.dp),
                contentAlignment = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) { if (a != null) Icon(a.icon(), null, Modifier.size(28.dp)) }
        },
    ) { RecordingCard(row, onOpen, longPressMenu) { a -> onAction(r, a) } }
}

@Composable
private fun RecordingCard(row: HomeRow, onOpen: (Long) -> Unit, longPressMenu: Boolean, onAction: (RowAction) -> Unit) {
    val r = row.rec
    val ready = r.status == Status.READY
    var menu by remember { mutableStateOf(false) }
    val actions = rowActions(r)
    Box {
        Card(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .combinedClickable(onClickLabel = "Abrir relatório", onLongClickLabel = if (longPressMenu) "Abrir menu" else null, onLongClick = if (longPressMenu) ({ menu = true }) else null) { onOpen(r.id) }
                .semantics { customActions = actions.map { a -> CustomAccessibilityAction(a.label(r)) { onAction(a); true } } },   // as mesmas ações para o TalkBack
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Column(Modifier.padding(start = 16.dp, top = 8.dp, end = 4.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(recordingTitle(r), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (r.pinned) Icon(Icons.Default.PushPin, "Fixada", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    IconButton({ onAction(RowAction.STAR) }, Modifier.size(48.dp)) {
                        Icon(
                            if (r.starred) Icons.Default.Star else Icons.Default.StarBorder, if (r.starred) "Desfavoritar" else "Favoritar",
                            Modifier.size(22.dp), tint = if (r.starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        DropdownMenu(menu, { menu = false }) {
            actions.forEach { a ->
                DropdownMenuItem({ Text(a.label(r)) }, { menu = false; onAction(a) }, leadingIcon = { Icon(a.icon(), null) })
            }
        }
    }
}
