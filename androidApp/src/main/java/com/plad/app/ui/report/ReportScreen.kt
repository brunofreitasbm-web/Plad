package com.plad.app.ui.report

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.plad.app.ui.*
import com.plad.app.ui.theme.OnWhatsAppGreen
import com.plad.app.ui.theme.WhatsAppGreen
import com.plad.shared.model.*
import kotlinx.coroutines.launch

private val tabs = listOf("Análise", "Ata", "Mapa", "Conversar", "Texto")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(
    rec: Recording,
    report: Report?,
    segments: List<Segment>,
    itemsPerBlock: Int,
    ask: suspend (String) -> String,
    buildMessage: (internal: Boolean) -> String,
    onShareWhatsApp: (text: String, internal: Boolean, attachPdf: Boolean) -> Unit,
    onBack: () -> Unit,
    dark: Boolean = false,
    onRetry: () -> Unit = {},
    onAnalyze: () -> Unit = {},
    onKeepAudio: (Boolean) -> Unit = {},
    startInternal: Boolean = false,
    startAttachPdf: Boolean = false,
    speakerPrompt: Boolean = false,
    onSaveSpeakerNames: (Map<String, String>) -> Unit = {},
    onEditSegment: (original: Segment, newText: String) -> Unit = { _, _ -> },
    onReanalyze: () -> Unit = {},
    now: Long = System.currentTimeMillis(),
) {
    // os nomes escolhidos valem em tudo que aparece aqui; os rótulos originais continuam nos trechos guardados
    val rawReport = report
    val report = remember(rawReport, rec.speakerNames) { rawReport?.withNames(rec.speakerNames) }
    val rawSegments = segments
    val segments = remember(rawSegments, rec.speakerNames) { rawSegments.withNames(rec.speakerNames) }
    var askDismissed by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var sharing by remember { mutableStateOf(false) }
    var snippetOf by remember { mutableStateOf<Item?>(null) }
    // true depois de editar um trecho nesta tela: o relatório continua o de antes (só a transcrição muda)
    var edited by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(recordingTitle(rec), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onBack, Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } },
            )
        },
        bottomBar = {
            if (report != null) Surface(tonalElevation = 3.dp) {
                Button(
                    { sharing = true },
                    Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 56.dp).navigationBarsPadding(),
                    colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = OnWhatsAppGreen),
                ) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(8.dp)); Text("Enviar no WhatsApp", style = MaterialTheme.typography.titleMedium) }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (rec.audioPath != null && rec.audioDeletedAt == null) KeepAudioRow(rec.keepAudio, onKeepAudio)
            if (report == null) {
                if (rec.status == Status.ERROR) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Não consegui terminar esta gravação. Seu áudio está guardado, é só tentar de novo.", style = MaterialTheme.typography.bodyLarge)
                        Button(onRetry, Modifier.heightIn(min = 48.dp)) { Text("Tentar de novo") }
                    }
                } else if (rec.status == Status.READY) {
                    Column(Modifier.fillMaxSize()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Esta gravação só tem a transcrição. Gere a análise quando quiser.", style = MaterialTheme.typography.bodyLarge)
                            Button(onAnalyze, Modifier.heightIn(min = 48.dp)) { Text("Gerar análise") }
                        }
                        // a transcrição fica à vista: é o que o ajuste "Analisar automaticamente" desligado entrega
                        Box(Modifier.weight(1f)) {
                            TranscriptTab(
                                rawSegments, segments, rec.speakerNames, emptyList(), onSaveSpeakerNames,
                                false, { o, t -> onEditSegment(o, t) }, onAnalyze,
                            )
                        }
                    }
                } else Text(statusLabel(rec.status), Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge)
                return@Column
            }
            ScrollableTabRow(tab, edgePadding = 8.dp, containerColor = MaterialTheme.colorScheme.background) {
                tabs.forEachIndexed { i, t -> Tab(tab == i, { tab = i }, Modifier.heightIn(min = 48.dp), text = { Text(t) }) }
            }
            if (!askDismissed && tab != 4 && SpeakerNames.shouldAsk(rec, rawSegments, speakerPrompt, now)) SpeakerAsk({ tab = 4 }, { askDismissed = true })
            when (tab) {
                0 -> AnalysisTab(report.analise, itemsPerBlock) { snippetOf = it }
                1 -> MinutesTab(report, itemsPerBlock) { snippetOf = it }
                2 -> if (report.mapaMarkdown.isBlank()) Text("Não há mapa para esta conversa.", Modifier.padding(24.dp)) else MindMap(report.mapaMarkdown, dark, Modifier.fillMaxSize())
                3 -> ChatTab(ask)
                else -> TranscriptTab(
                    rawSegments, segments, rec.speakerNames, rawReport?.ata?.participantes.orEmpty(), onSaveSpeakerNames,
                    edited, { o, t -> edited = true; onEditSegment(o, t) }, { edited = false; onReanalyze() },
                )
            }
        }
    }
    snippetOf?.let { SnippetDialog(it, segments) { snippetOf = null } }
    if (sharing) WhatsAppSheet(buildMessage, startInternal, startAttachPdf, { sharing = false }) { text, internal, pdf -> sharing = false; onShareWhatsApp(text, internal, pdf) }
}

@Composable
private fun KeepAudioRow(keep: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(keep, role = Role.Switch, onValueChange = onChange).padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text("Manter este áudio")
        Text("O áudio desta conversa não será apagado.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(keep, null)
}

@Composable
private fun AnalysisTab(a: Analysis, limit: Int, onItem: (Item) -> Unit) = LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item { Text("Tudo pronto. Sua análise está aqui.", style = MaterialTheme.typography.titleMedium) }
    a.chanceFechar?.let { c -> item {
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.padding(16.dp)) {
                Text("Chance de fechar: ${mapOf("baixa" to "baixa", "media" to "média", "alta" to "alta")[c] ?: c}", style = MaterialTheme.typography.titleSmall)
                a.justificativaChance?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    } }
    val blocks = listOf("Insights e oportunidades" to a.insights, "Riscos e objeções" to a.riscos, "Compromissos e pendências" to a.pendencias, "Recomendações da IA" to a.recomendacoes)
    blocks.filter { it.second.isNotEmpty() }.forEach { (title, list) -> item(key = title) { ItemBlock(title, list, limit, onItem) } }
    if (blocks.all { it.second.isEmpty() }) item { Text("Não houve fala suficiente para analisar.", style = MaterialTheme.typography.bodyLarge) }
}

@Composable
private fun MinutesTab(r: Report, limit: Int, onItem: (Item) -> Unit) = LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (r.resumo.isNotBlank()) item { TextBlock("Resumo", r.resumo) }
    if (r.tarefas.isNotEmpty()) item { ItemBlock("Tarefas", r.tarefas, limit, onItem) }
    if (r.ata.participantes.isNotEmpty()) item { TextBlock("Participantes", r.ata.participantes.joinToString(", ")) }
    if (r.ata.pauta.isNotEmpty()) item { TextBlock("Pauta", r.ata.pauta.joinToString("\n") { "• $it" }) }
    if (r.ata.deliberacoes.isNotEmpty()) item { ItemBlock("Deliberações", r.ata.deliberacoes, limit, onItem) }
    if (r.ata.encaminhamentos.isNotEmpty()) item { ItemBlock("Encaminhamentos", r.ata.encaminhamentos, limit, onItem) }
}

@Composable
private fun TextBlock(title: String, body: String) = Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Um assunto por cartão, no máximo [limit] itens à vista; o resto em "Ver mais". */
@Composable
fun ItemBlock(title: String, items: List<Item>, limit: Int, onItem: (Item) -> Unit) {
    var all by remember { mutableStateOf(false) }
    val shown = if (all) items else items.take(limit)
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            shown.forEach { ItemRow(it, onItem) }
            if (items.size > limit) TextButton({ all = !all }, Modifier.heightIn(min = 48.dp)) { Text(if (all) "Ver menos" else "Ver mais (${items.size - limit})") }
        }
    }
}

@Composable
private fun ItemRow(item: Item, onItem: (Item) -> Unit) {
    val who = listOfNotNull(item.minuto?.let { "min $it" }, item.falante).joinToString(" · ")
    val owner = listOfNotNull(item.responsavel, item.prazo?.let { "até $it" }).joinToString(" ")
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .then(if (item.minuto != null) Modifier.clickable(onClickLabel = "Ver o trecho da conversa") { onItem(item) } else Modifier)
            .padding(vertical = 6.dp),
    ) {
        Text(item.texto, style = MaterialTheme.typography.bodyLarge)
        if (owner.isNotBlank()) Text(owner, style = MaterialTheme.typography.bodyMedium)
        if (who.isNotBlank()) Text(who, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

/** Trecho da transcrição em volta do minuto citado (30 s antes até 90 s depois). */
@Composable
private fun SnippetDialog(item: Item, segments: List<Segment>, onDismiss: () -> Unit) {
    val from = (item.minuto ?: 0) * 60_000L - 30_000
    val near = segments.filter { it.startMs in from until from + 120_000 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Trecho · min ${item.minuto}") },
        text = {
            if (near.isEmpty()) Text("Não encontrei esse trecho na transcrição.")
            else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(near) { SegmentRow(it) } }
        },
        confirmButton = { TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text("Fechar") } },
    )
}

@Composable
private fun SegmentRow(s: Segment) = Column {
    Text("${s.speaker} · ${clock(s.startMs)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    Text(s.text, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun SpeakerAsk(onName: () -> Unit, onDismiss: () -> Unit) = Card(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
) {
    Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Quem são essas pessoas?", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        TextButton(onName, Modifier.heightIn(min = 48.dp)) { Text("Dar nome") }
        TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text("Agora não") }
    }
}

@Composable
private fun TranscriptTab(
    rawSegments: List<Segment>, segments: List<Segment>, names: Map<String, String>, suggestions: List<String>,
    onSave: (Map<String, String>) -> Unit,
    edited: Boolean, onEditSegment: (Segment, String) -> Unit, onReanalyze: () -> Unit,
) {
    var editing by remember { mutableStateOf<SpeakerInfo?>(null) }
    var editingSegment by remember { mutableStateOf<Segment?>(null) }   // o trecho original (rótulos sem nomes trocados)
    val speakers = remember(rawSegments, names) { SpeakerNames.speakers(rawSegments, names) }
    if (segments.isEmpty()) Text("A transcrição não ficou guardada neste aparelho.", Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge)
    else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (edited) item(key = "editado") { EditedNotice(onReanalyze) }
        if (speakers.size >= 2) item(key = "quem-falou") { WhoSpoke(speakers) { editing = it } }
        itemsIndexed(segments) { i, seg ->
            // tocar no trecho abre a edição do texto
            Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Editar o texto") { editingSegment = rawSegments.getOrNull(i) }) { SegmentRow(seg) }
        }
    }
    editingSegment?.let { seg ->
        EditSegmentDialog(seg, { editingSegment = null }) { value -> editingSegment = null; onEditSegment(seg, value) }
    }
    editing?.let { sp ->
        SpeakerDialog(sp, names[sp.label].orEmpty(), suggestions.filter { s -> s.isNotBlank() && speakers.none { it.name == s } }.distinct(), { editing = null }) { value ->
            editing = null
            onSave(if (value.isBlank()) names - sp.label else names + (sp.label to value))
        }
    }
}

/** Uma linha por falante: nome atual, tempo de fala e um trecho de exemplo. Tocar abre a edição. */
@Composable
private fun WhoSpoke(speakers: List<SpeakerInfo>, onEdit: (SpeakerInfo) -> Unit) =
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Quem falou", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            speakers.forEach { sp ->
                Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Mudar o nome") { onEdit(sp) }.padding(vertical = 6.dp)) {
                    Text("${sp.name} · ${SpeakerNames.speakTime(sp.speakMs)}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Text("“${sp.sample}”", style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

/** Depois de editar a transcrição: o relatório é o de antes; o botão gera a análise de novo com o texto corrigido. */
@Composable
private fun EditedNotice(onReanalyze: () -> Unit) = Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Relatório foi gerado antes desta edição", style = MaterialTheme.typography.titleSmall)
        TextButton(onReanalyze, Modifier.heightIn(min = 48.dp)) { Text("Gerar análise de novo") }
    }
}

/** Corrige o texto de um trecho; o falante e os tempos não mudam. */
@Composable
private fun EditSegmentDialog(seg: Segment, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var value by remember { mutableStateOf(seg.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar texto · ${clock(seg.startMs)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(seg.speaker, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth(), label = { Text("Texto do trecho") }, minLines = 2, maxLines = 6)
            }
        },
        confirmButton = { TextButton({ onSave(value) }, Modifier.heightIn(min = 48.dp), enabled = value.isNotBlank() && value.trim() != seg.text) { Text("Salvar") } },
        dismissButton = { TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text("Cancelar") } },
    )
}

@Composable
private fun SpeakerDialog(sp: SpeakerInfo, current: String, suggestions: List<String>, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var value by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quem é ${sp.label}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value, { value = it.take(SpeakerNames.MAX_NAME) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nome") })
                Text("“${sp.sample}”", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (suggestions.isNotEmpty()) {
                    Text("Da ata:", style = MaterialTheme.typography.labelLarge)
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        suggestions.forEach { AssistChip({ value = it.take(SpeakerNames.MAX_NAME) }, { Text(it) }, Modifier.heightIn(min = 48.dp)) }
                    }
                }
            }
        },
        confirmButton = { TextButton({ onSave(value.trim()) }, Modifier.heightIn(min = 48.dp)) { Text("Salvar") } },
        dismissButton = { TextButton(onDismiss, Modifier.heightIn(min = 48.dp)) { Text("Cancelar") } },
    )
}

private data class Msg(val mine: Boolean, val text: String)

@Composable
private fun ChatTab(ask: suspend (String) -> String) {
    var msgs by remember { mutableStateOf(listOf<Msg>()) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    fun send() {
        val q = input.trim().ifEmpty { return }
        input = ""; busy = true; msgs = msgs + Msg(true, q)
        scope.launch {
            val a = try { ask(q) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { "Não consegui responder agora. Tente de novo em instantes." }
            msgs = msgs + Msg(false, a); busy = false
            list.animateScrollToItem(msgs.lastIndex)
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (msgs.isEmpty()) item { Text("Pergunte qualquer coisa sobre esta conversa. Ex.: \"O que ficou combinado sobre o prazo?\"", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(msgs) { m ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.mine) Arrangement.End else Arrangement.Start) {
                    Surface(shape = MaterialTheme.shapes.medium, color = if (m.mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.widthIn(max = 320.dp)) {
                        Text(m.text, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            if (busy) item { Text("Pensando…", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium) }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Pergunte à gravação") }, maxLines = 3)
            IconButton(::send, Modifier.size(48.dp), enabled = !busy && input.isNotBlank()) { Icon(Icons.AutoMirrored.Filled.Send, "Enviar pergunta") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WhatsAppSheet(buildMessage: (Boolean) -> String, startInternal: Boolean, startAttachPdf: Boolean, onDismiss: () -> Unit, onSend: (String, Boolean, Boolean) -> Unit) {
    var internal by remember { mutableStateOf(startInternal) }
    var attachPdf by remember { mutableStateOf(startAttachPdf) }
    var text by remember(internal) { mutableStateOf(buildMessage(internal)) }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding().imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Enviar no WhatsApp", style = MaterialTheme.typography.titleLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(!internal, { internal = false }, SegmentedButtonDefaults.itemShape(0, 2), Modifier.heightIn(min = 48.dp)) { Text("Para participantes") }
                SegmentedButton(internal, { internal = true }, SegmentedButtonDefaults.itemShape(1, 2), Modifier.heightIn(min = 48.dp)) { Text("Interna") }
            }
            if (internal) Text("Esta versão inclui riscos e recomendações. Não envie a clientes.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Mensagem (você pode editar)") }, minLines = 6, maxLines = 12)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Checkbox) { attachPdf = !attachPdf },
                verticalAlignment = Alignment.CenterVertically,
            ) { Checkbox(attachPdf, null); Spacer(Modifier.width(8.dp)); Text("Anexar o PDF do relatório") }
            Button(
                { onSend(text, internal, attachPdf) }, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = OnWhatsAppGreen),
            ) { Text("Escolher contato e enviar", style = MaterialTheme.typography.titleMedium) }
        }
    }
}
