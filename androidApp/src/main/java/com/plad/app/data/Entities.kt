package com.plad.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import com.plad.shared.model.Focus
import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.Highlight
import com.plad.shared.model.Recording
import com.plad.shared.model.Segment
import com.plad.shared.model.Status
import com.plad.shared.model.TermStatus
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

@Entity
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val title: String, val startedAt: Long, val durationMs: Long, val source: String, val status: Status,
    val audioPath: String?, val audioDeletedAt: Long?, val readyAt: Long?, val keepAudio: Boolean,
    val client: String?, val focus: Focus, val driveDocId: String?, val remoteTranscriptId: String?, val error: String?,
    // Colunas da versão 3 do banco (veja MIGRATION_2_3): o padrão aqui precisa ser igual ao da migração.
    @ColumnInfo(defaultValue = "0") val pinned: Boolean = false,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    @ColumnInfo(defaultValue = "0") val starred: Boolean = false,
    @ColumnInfo(defaultValue = "'{}'") val speakerNames: String = "{}",
)

@Entity(indices = [Index("recordingId")])
data class SegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val recordingId: Long, val speaker: String, val startMs: Long, val endMs: Long, val text: String,
)

/** Busca por texto: sem acento e sem diferença de maiúscula (tokenizador unicode61). */
@Fts4(contentEntity = SegmentEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity
data class SegmentFts(val text: String)

@Entity(indices = [Index("recordingId")])
data class HighlightEntity(@PrimaryKey(autoGenerate = true) val id: Long, val recordingId: Long, val atMs: Long, val note: String)

/** Relatório inteiro como JSON: o formato muda mais que o banco. */
@Entity
data class ReportEntity(@PrimaryKey val recordingId: Long, val json: String)

// shortcut: termKey único evita duplicata de termo; sem migração porque o banco ainda não foi lançado.
@Entity(indices = [Index("status"), Index("termKey", unique = true)])
data class GlossaryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val term: String, val termKey: String, val variants: String, val expansion: String?, val definition: String?,
    val area: String?, val client: String?, val seen: Int, val confidence: Double, val status: TermStatus,
    val firstSeen: Long, val lastSeen: Long, val examples: String, val question: String?,
    /** termo + variantes + expansão, só para a busca. */
    val searchText: String,
)

@Fts4(contentEntity = GlossaryEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity
data class GlossaryFts(val searchText: String)

private val strings = ListSerializer(String.serializer())

private val names = MapSerializer(String.serializer(), String.serializer())

fun Recording.toEntity() = RecordingEntity(
    id, title, startedAt, durationMs, source, status, audioPath, audioDeletedAt, readyAt, keepAudio, client, focus, driveDocId, remoteTranscriptId, error,
    pinned, archived, starred, Json.encodeToString(names, speakerNames),
)
fun RecordingEntity.toModel() = Recording(
    id, title, startedAt, durationMs, source, status, audioPath, audioDeletedAt, readyAt, keepAudio, client, focus, driveDocId, remoteTranscriptId, error,
    pinned, archived, starred, runCatching { Json.decodeFromString(names, speakerNames) }.getOrDefault(emptyMap()),
)
fun Segment.toEntity() = SegmentEntity(0, recordingId, speaker, startMs, endMs, text)
fun SegmentEntity.toModel() = Segment(recordingId, speaker, startMs, endMs, text)
fun Highlight.toEntity() = HighlightEntity(0, recordingId, atMs, note)
fun HighlightEntity.toModel() = Highlight(recordingId, atMs, note)

fun GlossaryEntry.toEntity() = GlossaryEntity(
    id, term, term.trim().lowercase(), Json.encodeToString(strings, variants), expansion, definition, area, client, seen, confidence, status,
    firstSeen, lastSeen, Json.encodeToString(strings, examples), question,
    (listOf(term) + variants + listOfNotNull(expansion)).joinToString(" "),
)
fun GlossaryEntity.toModel() = GlossaryEntry(
    id, term, Json.decodeFromString(strings, variants), expansion, definition, area, client, seen, confidence, status,
    firstSeen, lastSeen, Json.decodeFromString(strings, examples), question,
)
