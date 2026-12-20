package com.plad.app.backup

import com.plad.shared.model.Focus
import com.plad.shared.model.GlossaryEntry
import com.plad.shared.model.GlossaryRepository
import com.plad.shared.model.Recording
import com.plad.shared.model.RecordingRepository
import com.plad.shared.model.Report
import com.plad.shared.model.Segment
import com.plad.shared.model.Status
import com.plad.shared.model.TermStatus
import com.plad.shared.settings.AllSettings
import com.plad.shared.settings.Control
import com.plad.shared.settings.Setting
import com.plad.shared.settings.SettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup em zip: `settings.json` (sem chaves de API), `glossary.csv`, `recordings/<id>.json` (dados, relatório e transcrição)
 * e `audio/<id>.m4a` só para os áudios que ainda existem. Os JSON vêm antes dos áudios, então a importação lê o zip numa passada só.
 */
class BackupZip(
    private val recordings: RecordingRepository,
    private val glossary: GlossaryRepository,
    private val settings: SettingsStore,
    private val all: List<Setting<*>> = AllSettings.all,
) {
    @Serializable private class Seg(val speaker: String, val startMs: Long, val endMs: Long, val text: String)
    @Serializable private class Entry(
        val title: String, val startedAt: Long, val durationMs: Long, val source: String, val status: String,
        val readyAt: Long?, val keepAudio: Boolean, val client: String?, val focus: String, val driveDocId: String?,
        val hasAudio: Boolean, val report: Report?, val segments: List<Seg>,
        // Campos novos: backups antigos não têm, então precisam de padrão.
        val pinned: Boolean = false, val archived: Boolean = false, val starred: Boolean = false, val speakerNames: Map<String, String> = emptyMap(),
    )

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun export(out: OutputStream) = ZipOutputStream(out).use { zip ->
        fun entry(name: String, bytes: ByteArray) { zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() }
        entry("settings.json", exportSettings().toString().toByteArray())
        entry("glossary.csv", glossaryCsv().toByteArray())
        val list = recordings.observeAll().first()
        val audio = mutableListOf<Pair<Long, File>>()
        for (r in list) {
            val file = r.audioPath?.let(::File)?.takeIf { r.audioDeletedAt == null && it.exists() }
            file?.let { audio += r.id to it }
            val e = Entry(r.title, r.startedAt, r.durationMs, r.source, r.status.name, r.readyAt, r.keepAudio, r.client, r.focus.name, r.driveDocId,
                file != null, recordings.report(r.id), recordings.segments(r.id).map { Seg(it.speaker, it.startMs, it.endMs, it.text) },
                r.pinned, r.archived, r.starred, r.speakerNames)
            entry("recordings/${r.id}.json", json.encodeToString(Entry.serializer(), e).toByteArray())
        }
        for ((id, f) in audio) { zip.putNextEntry(ZipEntry("audio/$id.m4a")); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry() }
    }

    /** Recria tudo como dados novos (ids novos); os áudios vão para [audioDir]. */
    suspend fun import(input: InputStream, audioDir: File) {
        val newIds = mutableMapOf<Long, Long>()
        val zip = ZipInputStream(input)
        while (true) {
            val e = zip.nextEntry ?: break
            when {
                e.name == "settings.json" -> importSettings(json.parseToJsonElement(String(zip.readBytes())).jsonObject)
                e.name == "glossary.csv" -> parseCsv(String(zip.readBytes())).drop(1).forEach { glossary.upsert(entryOf(it)) }
                e.name.startsWith("recordings/") -> {
                    val oldId = e.name.substringAfter('/').substringBefore('.').toLong()
                    val d = json.decodeFromString(Entry.serializer(), String(zip.readBytes()))
                    val id = recordings.insert(Recording(
                        title = d.title, startedAt = d.startedAt, durationMs = d.durationMs, source = d.source, status = Status.valueOf(d.status),
                        readyAt = d.readyAt, keepAudio = d.keepAudio, client = d.client, focus = Focus.valueOf(d.focus), driveDocId = d.driveDocId,
                        pinned = d.pinned, archived = d.archived, starred = d.starred, speakerNames = d.speakerNames,
                    ))
                    newIds[oldId] = id
                    recordings.saveSegments(id, d.segments.map { Segment(id, it.speaker, it.startMs, it.endMs, it.text) })
                    d.report?.let { recordings.saveReport(id, it) }
                }
                e.name.startsWith("audio/") -> {
                    val id = newIds[e.name.substringAfter('/').substringBefore('.').toLong()] ?: continue
                    audioDir.mkdirs()
                    val f = File(audioDir, "$id.m4a")
                    f.outputStream().use { zip.copyTo(it) }
                    recordings.update(recordings.get(id)!!.copy(audioPath = f.path))
                }
            }
        }
    }

    // ---- ajustes ----
    private fun exportSettings(): JsonObject = JsonObject(buildMap {
        for (s in all) {
            if ((s.control as? Control.Text)?.secret == true) continue          // chaves de API nunca saem do aparelho
            val v = value(s)
            if (v != s.default) put(s.key, when (v) { is Boolean -> JsonPrimitive(v); is Int -> JsonPrimitive(v); else -> JsonPrimitive(v.toString()) })
        }
    })

    private fun <T : Any> value(s: Setting<T>): Any = settings.get(s)

    @Suppress("UNCHECKED_CAST")
    private fun importSettings(o: JsonObject) {
        for (s in all) {
            val p = o[s.key] as? JsonPrimitive ?: continue
            when (s.default) {
                is Boolean -> p.booleanOrNull?.let { settings.set(s as Setting<Boolean>, it) }
                is Int -> p.intOrNull?.let { settings.set(s as Setting<Int>, it) }
                is String -> settings.set(s as Setting<String>, p.content)
            }
        }
    }

    // ---- glossário em CSV (todos os campos entre aspas; "|" separa listas) ----
    private val header = listOf("term", "variants", "expansion", "definition", "area", "client", "seen", "confidence", "status", "firstSeen", "lastSeen", "examples", "question")

    private suspend fun glossaryCsv(): String {
        val rows = TermStatus.entries.flatMap { glossary.byStatus(it) }.map { g ->
            listOf(g.term, g.variants.joinToString("|"), g.expansion ?: "", g.definition ?: "", g.area ?: "", g.client ?: "", g.seen.toString(),
                g.confidence.toString(), g.status.name, g.firstSeen.toString(), g.lastSeen.toString(), g.examples.joinToString("|"), g.question ?: "")
        }
        return (listOf(header) + rows).joinToString("\n") { row -> row.joinToString(",") { "\"" + it.replace("\"", "\"\"") + "\"" } }
    }

    private fun entryOf(c: List<String>) = GlossaryEntry(
        term = c[0], variants = c[1].split("|").filter { it.isNotEmpty() }, expansion = c[2].ifEmpty { null }, definition = c[3].ifEmpty { null },
        area = c[4].ifEmpty { null }, client = c[5].ifEmpty { null }, seen = c[6].toInt(), confidence = c[7].toDouble(), status = TermStatus.valueOf(c[8]),
        firstSeen = c[9].toLong(), lastSeen = c[10].toLong(), examples = c[11].split("|").filter { it.isNotEmpty() }, question = c[12].ifEmpty { null },
    )

    private fun parseCsv(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>(); var row = mutableListOf<String>(); val f = StringBuilder(); var quoted = false; var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { f.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == ',' -> { row.add(f.toString()); f.clear() }
                !quoted && c == '\n' -> { row.add(f.toString()); f.clear(); rows.add(row); row = mutableListOf() }
                else -> f.append(c)
            }
            i++
        }
        if (f.isNotEmpty() || row.isNotEmpty()) { row.add(f.toString()); rows.add(row) }
        return rows
    }
}
