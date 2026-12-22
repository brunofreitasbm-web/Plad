package com.plad.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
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
import com.plad.app.ui.theme.LocalBrand
import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.Recording
import com.plad.shared.model.RecordingRepository
import com.plad.shared.model.Status
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Uma linha da lista: a gravação, o insight principal, a contagem, na busca o trecho encontrado e, na primeira pronta, o desenho da conversa. */
data class HomeRow(val rec: Recording, val insight: String? = null, val risks: Int = 0, val pendings: Int = 0, val snippet: String? = null, val wave: List<Float> = emptyList(), val pins: List<Float> = emptyList())

private val homeCache = java.util.concurrent.ConcurrentHashMap<Pair<Long, Long?>, HomeRow>()

/** A primeira gravação pronta da lista ganha o cartão cheio. */
fun heroId(recs: List<Recording>): Long? = recs.firstOrNull { it.status == Status.READY }?.id

/** Monta as linhas: insight principal e contagens das prontas; com busca, o trecho encontrado. */
suspend fun homeRows(repo: RecordingRepository, recs: List<Recording>, query: String, cache: MutableMap<Pair<Long, Long?>, HomeRow> = homeCache): List<HomeRow> {
    val q = query.trim()
    if (q.isEmpty()) {
        cache.keys.retainAll { (id, _) -> recs.any { it.id == id } }
        val hero = heroId(recs)
        return recs.map { r ->
            if (r.status != Status.READY) return@map HomeRow(r)
            // o relatório de uma gravação pronta só muda quando readyAt muda: não decodifica o JSON de novo a cada emissão
            val key = r.id to r.readyAt
            val row = cache.getOrPut(key) {
                val a = repo.report(r.id)
                HomeRow(r, a?.analise?.insights?.firstOrNull()?.texto ?: a?.resumo?.takeIf { it.isNotBlank() }, a?.analise?.riscos?.size ?: 0, a?.analise?.pendencias?.size ?: 0,
                    pins = a?.let { pinPositions(keyMinutes(it), r.durationMs) }.orEmpty())
            }
            // só o cartão principal desenha a onda: não lê a transcrição das outras
            val full = if (r.id != hero || row.wave.isNotEmpty()) row else row.copy(wave = speechLevels(repo.segments(r.id), r.durationMs)).also { cache[key] = it }
            full.let { it.copy(rec = r, insight = it.insight?.let { t -> com.plad.shared.model.SpeakerNames.apply(t, r.speakerNames) }) }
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

    var searching by rememberSaveable { mutableStateOf(false) }
    val searchOpen = searching || query.isNotEmpty()
    fun closeSearch() { searching = false; onQuery("") }
    BackHandler(searchOpen) { closeSearch() }
    val hero = if (query.isBlank()) heroId(visible.map { it.rec }) else null

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).imePadding(),
            contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 180.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                if (searchOpen) SearchField(query, onQuery, autoFocus = searching, onClose = ::closeSearch)
                else Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Conversas", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                    IconButton({ searching = true }, Modifier.size(48.dp)) { Icon(Icons.Default.Search, "Buscar nas conversas") }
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
                key(epoch) { SwipeRecordingCard(row, row.rec.id == hero, onOpen, swipeAction(swipeRight), swipeAction(swipeLeft), longPressMenu, ::act) }
            }
        }
        RecordDock(recorder.recording, onRecord, Modifier.align(Alignment.BottomCenter))
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 128.dp))
    }
    saving?.let { r -> SaveSheet({ saving = null }) { f -> saving = null; onSave(r, f) } }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, autoFocus: Boolean, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (autoFocus && query.isEmpty()) focus.requestFocus() }
    OutlinedTextField(
        query, onQuery, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, shape = CircleShape,
        placeholder = { Text("Buscar nas conversas") }, leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = { IconButton(onClose, Modifier.size(48.dp)) { Icon(Icons.Default.Clear, "Fechar busca") } },
    )
}

/** O desenho fixo da barra de gravar: só identidade, não representa som. */
private val dockWave = List(64) { i -> (0.25f + 0.75f * abs(sin(i * 0.55f) * cos(i * 0.21f))) }

/** Barra de gravar: vai até a borda de baixo, por trás da navegação do sistema. */
@Composable
private fun RecordDock(recording: Boolean, onRecord: () -> Unit, modifier: Modifier) {
    val brand = LocalBrand.current
    Box(
        modifier.fillMaxWidth().background(brand.surface, RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)).navigationBarsPadding().height(120.dp),
        contentAlignment = Alignment.Center,
    ) {
        SpeechWave(dockWave, brand.wave.copy(alpha = 0.55f), Modifier.fillMaxWidth().height(60.dp))
        Box(Modifier.size(112.dp).background(brand.surface, CircleShape))
        LargeFloatingActionButton(
            onClick = onRecord,
            modifier = Modifier.size(88.dp).semantics { contentDescription = if (recording) "Gravando. Voltar para a gravação" else "Gravar" },
            shape = CircleShape, containerColor = brand.action, contentColor = brand.onAction,
            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
        ) { Icon(if (recording) Icons.Default.GraphicEq else Icons.Default.Mic, null, Modifier.size(38.dp)) }
    }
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
private fun SwipeRecordingCard(row: HomeRow, hero: Boolean, onOpen: (Long) -> Unit, right: RowAction?, left: RowAction?, longPressMenu: Boolean, onAction: (Recording, RowAction) -> Unit) {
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
                Modifier.fillMaxSize().background(bg, MaterialTheme.shapes.large).padding(horizontal = 24.dp),
                contentAlignment = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) { if (a != null) Icon(a.icon(), null, Modifier.size(28.dp)) }
        },
    ) { RecordingCard(row, hero, onOpen, longPressMenu) { a -> onAction(r, a) } }
}

/** [hero]: a pronta mais recente, cheia de cor e com o desenho da conversa. As outras são contornadas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordingCard(row: HomeRow, hero: Boolean, onOpen: (Long) -> Unit, longPressMenu: Boolean, onAction: (RowAction) -> Unit) {
    val r = row.rec
    val brand = LocalBrand.current
    val scheme = MaterialTheme.colorScheme
    val soft = if (hero) brand.onSoft else scheme.onSurfaceVariant
    var menu by remember { mutableStateOf(false) }
    val actions = rowActions(r)
    Box {
        Surface(
            shape = MaterialTheme.shapes.large, color = if (hero) brand.surface else scheme.surfaceContainerLow, contentColor = if (hero) brand.on else scheme.onSurface,
            border = if (hero) null else BorderStroke(1.5.dp, scheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.large)
                .combinedClickable(onClickLabel = "Abrir relatório", onLongClickLabel = if (longPressMenu) "Abrir menu" else null, onLongClick = if (longPressMenu) ({ menu = true }) else null) { onOpen(r.id) }
                .semantics { customActions = actions.map { a -> CustomAccessibilityAction(a.label(r)) { onAction(a); true } } },   // as mesmas ações para o TalkBack
        ) {
            Column(Modifier.padding(start = 18.dp, top = 6.dp, end = 6.dp, bottom = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        listOfNotNull(dateLabel(r.startedAt), r.durationMs.takeIf { it > 0 }?.let(::durationLabel)).joinToString(" · "),
                        Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = soft,
                    )
                    if (r.pinned) Icon(Icons.Default.PushPin, "Fixada", Modifier.size(18.dp), tint = soft)
                    IconButton({ onAction(RowAction.STAR) }, Modifier.size(48.dp)) {
                        Icon(
                            if (r.starred) Icons.Default.Star else Icons.Default.StarBorder, if (r.starred) "Desfavoritar" else "Favoritar",
                            Modifier.size(22.dp), tint = if (!r.starred) soft else if (hero) brand.action else scheme.primary,
                        )
                    }
                }
                Column(Modifier.padding(end = 12.dp)) {
                    Text(recordingTitle(r), style = if (hero) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    when {
                        row.snippet != null -> Text(row.snippet, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        r.status == Status.READY -> {
                            Text(row.insight ?: "Sem conteúdo para analisar.", style = MaterialTheme.typography.bodyLarge, maxLines = if (hero) 3 else 2, overflow = TextOverflow.Ellipsis)
                            if (hero && row.wave.isNotEmpty()) SpeechWave(row.wave, brand.wave, Modifier.padding(top = 14.dp).fillMaxWidth().height(40.dp), row.pins, brand.action)
                            val counts = listOfNotNull(
                                row.risks.takeIf { it > 0 }?.let { if (it == 1) "1 risco" else "$it riscos" },
                                row.pendings.takeIf { it > 0 }?.let { if (it == 1) "1 pendência" else "$it pendências" },
                            )
                            if (counts.isNotEmpty()) FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                counts.forEach {
                                    Text(
                                        it, Modifier.background(if (hero) brand.deep else scheme.primaryContainer, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
                                        style = MaterialTheme.typography.titleSmall, color = if (hero) brand.on else scheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                        r.status == Status.ERROR -> Text(statusLabel(r.status), style = MaterialTheme.typography.bodyMedium, color = scheme.error)
                        else -> {
                            Text(statusLabel(r.status), style = MaterialTheme.typography.bodyMedium, color = soft)
                            Steps(stepOf(r.status))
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

/** As quatro etapas; a que está em andamento usa a cor viva e o nome em destaque. */
@Composable
private fun Steps(step: Int) = Row(
    Modifier.padding(top = 10.dp).fillMaxWidth().clearAndSetSemantics { stateDescription = "Etapa $step de 4" }, horizontalArrangement = Arrangement.spacedBy(4.dp),
) {
    val scheme = MaterialTheme.colorScheme
    listOf("Gravado", "Transcrito", "Análise", "Pronto").forEachIndexed { i, name ->
        val n = i + 1
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.fillMaxWidth().height(5.dp).background(if (n < step) scheme.primary else if (n == step) scheme.tertiary else scheme.outlineVariant, CircleShape))
            Text(
                name, style = MaterialTheme.typography.labelMedium, fontWeight = if (n == step) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (n <= step) scheme.primary else scheme.onSurfaceVariant,
            )
        }
    }
}
