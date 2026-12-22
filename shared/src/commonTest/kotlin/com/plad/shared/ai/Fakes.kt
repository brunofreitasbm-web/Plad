package com.plad.shared.ai

import com.plad.shared.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.*

class FakeLlm(private val replies: MutableList<String>) : Llm {
    val calls = mutableListOf<Triple<String, String, String?>>()
    override suspend fun complete(system: String, user: String, cachedContext: String?, maxTokens: Int): String {
        calls += Triple(system, user, cachedContext); return replies.removeAt(0)
    }
}

/** Responde com uma lista de turnos prontos; repete o último quando acaba. */
class FakeToolLlm(private val turns: List<ToolTurn>) : ToolLlm {
    var calls = 0
    val contexts = mutableListOf<String?>()
    override suspend fun complete(system: String, user: String, cachedContext: String?, maxTokens: Int) = ""
    override suspend fun chat(system: String, messages: List<JsonObject>, tools: List<JsonObject>, cachedContext: String?, maxTokens: Int): ToolTurn {
        contexts += cachedContext
        return turns[minOf(calls++, turns.lastIndex)]
    }
}

fun toolUse(name: String, vararg args: Pair<String, String>, id: String = "t1") = ToolTurn(
    JsonArray(listOf(buildJsonObject {
        put("type", "tool_use"); put("id", id); put("name", name)
        put("input", buildJsonObject { args.forEach { (k, v) -> if (k == "confianca") put(k, v.toDouble()) else put(k, v) } })
    })), "tool_use")
val done = ToolTurn(JsonArray(listOf(buildJsonObject { put("type", "text"); put("text", "pronto") })), "end_turn")

class FakeGlossary : GlossaryRepository {
    val map = mutableMapOf<Long, GlossaryEntry>()
    private var next = 1L
    override suspend fun find(query: String, limit: Int) = map.values.filter { e -> (listOf(e.term) + e.variants).any { it.equals(query, true) } }
    override suspend fun get(id: Long) = map[id]
    override suspend fun upsert(e: GlossaryEntry): Long { val id = if (e.id == 0L) next++ else e.id; map[id] = e.copy(id = id); return id }
    override suspend fun byStatus(s: TermStatus) = map.values.filter { it.status == s }
    override suspend fun forContext(client: String?, area: String?, limit: Int) = map.values.filter { it.status == TermStatus.CONFIRMED }.take(limit)
    override fun observePending(): Flow<List<GlossaryEntry>> = MutableStateFlow(emptyList())
    override suspend fun clear() = map.clear()
    fun term(t: String) = map.values.first { it.term == t }
}

class FakeRecordings : RecordingRepository {
    val recs = mutableMapOf<Long, Recording>()
    val segs = mutableMapOf<Long, List<Segment>>()
    var hits = emptyList<SearchHit>()
    override suspend fun insert(r: Recording) = r.id.also { recs[it] = r }
    override suspend fun update(r: Recording) { recs[r.id] = r }
    override suspend fun delete(id: Long) { recs.remove(id); segs.remove(id) }
    override suspend fun get(id: Long) = recs[id]
    override fun observeAll(): Flow<List<Recording>> = MutableStateFlow(recs.values.toList())
    override suspend fun saveSegments(recordingId: Long, segments: List<Segment>) { segs[recordingId] = segments }
    override suspend fun segments(recordingId: Long) = segs[recordingId].orEmpty()
    override suspend fun saveReport(recordingId: Long, report: Report) {}
    override suspend fun report(recordingId: Long): Report? = null
    override suspend fun addHighlight(h: Highlight) {}
    override suspend fun highlights(recordingId: Long) = emptyList<Highlight>()
    /** Se preenchido, imita o AND do FTS: só devolve trechos que contêm todas as palavras da consulta. */
    var corpus: List<SearchHit>? = null
    override suspend fun search(query: String, limit: Int) = corpus?.let { c ->
        val w = Regex("[\\p{L}\\p{N}]+").findAll(query.lowercase()).map { it.value }.toList()
        c.filter { h -> w.all { it in h.snippet.lowercase() } }
    } ?: hits
}
