package com.plad.shared.model

import kotlinx.serialization.Serializable

enum class Status { RECORDED, UPLOADING, TRANSCRIBING, LEARNING, ANALYZING, READY, ERROR }
enum class Focus { AUTO, SALES, TEAM, GENERIC }

data class Recording(
    val id: Long = 0,
    val title: String = "",
    val startedAt: Long,
    val durationMs: Long = 0,
    val source: String = "mic",            // mic | meet | whatsapp | import
    val status: Status = Status.RECORDED,
    val audioPath: String? = null,
    val audioDeletedAt: Long? = null,
    val readyAt: Long? = null,
    val keepAudio: Boolean = false,
    val client: String? = null,            // cliente/projeto, usado pelo glossário
    val focus: Focus = Focus.AUTO,
    val driveDocId: String? = null,
    val remoteTranscriptId: String? = null,
    val error: String? = null,
    val pinned: Boolean = false,           // fixada no topo da lista
    val archived: Boolean = false,         // some da lista principal; fica em "Arquivadas"
    val starred: Boolean = false,          // favorita
    /** Nome escolhido para cada falante ("Falante A" -> "Bruno"). Os rótulos originais continuam nos trechos. */
    val speakerNames: Map<String, String> = emptyMap(),
)

data class Segment(val recordingId: Long, val speaker: String, val startMs: Long, val endMs: Long, val text: String)
data class Highlight(val recordingId: Long, val atMs: Long, val note: String = "")

/** Um ponto da análise, sempre ligado a um trecho da conversa. */
@Serializable
data class Item(
    val texto: String,
    val minuto: Int? = null,
    val falante: String? = null,
    val responsavel: String? = null,
    val prazo: String? = null,
)

@Serializable
data class Analysis(
    val foco: String = "generico",                 // vendas | equipe | generico
    val insights: List<Item> = emptyList(),
    val riscos: List<Item> = emptyList(),
    val pendencias: List<Item> = emptyList(),
    val recomendacoes: List<Item> = emptyList(),
    val chanceFechar: String? = null,              // baixa | media | alta (vendas)
    val justificativaChance: String? = null,
)

@Serializable
data class Minutes(
    val participantes: List<String> = emptyList(),
    val pauta: List<String> = emptyList(),
    val deliberacoes: List<Item> = emptyList(),
    val encaminhamentos: List<Item> = emptyList(),
)

@Serializable
data class Report(
    val titulo: String,
    val resumo: String,
    val tarefas: List<Item> = emptyList(),
    val analise: Analysis = Analysis(),
    val ata: Minutes = Minutes(),
    val mapaMarkdown: String = "",
    val etiquetas: List<String> = emptyList(),
)

data class SearchHit(val recordingId: Long, val startMs: Long, val snippet: String)

enum class TermStatus { SUGGESTED, CONFIRMED, IGNORED }

data class GlossaryEntry(
    val id: Long = 0,
    val term: String,
    val variants: List<String> = emptyList(),
    val expansion: String? = null,
    val definition: String? = null,
    val area: String? = null,
    val client: String? = null,
    val seen: Int = 1,
    val confidence: Double = 0.5,
    val status: TermStatus = TermStatus.SUGGESTED,
    val firstSeen: Long = 0,
    val lastSeen: Long = 0,
    val examples: List<String> = emptyList(),
    val question: String? = null,                  // dúvida deixada pelo agente para o usuário
)
