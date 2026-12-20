package com.plad.shared.model

/** Quem falou: uma linha por falante, com o nome atual, o tempo de fala e um trecho de exemplo. */
data class SpeakerInfo(val label: String, val name: String, val speakMs: Long, val sample: String)

/**
 * Nomes escolhidos para os falantes ("Falante A" -> "Bruno"). Os rótulos originais continuam gravados nos trechos;
 * os nomes só entram na hora de mostrar, exportar ou perguntar à IA. Tudo aqui é puro: sem IA e sem custo.
 */
object SpeakerNames {
    const val NO_SPEAKER = "Voz"          // rótulo de quem não separa falantes (DeepSeek): não há o que nomear
    const val MAX_NAME = 40
    private const val SAMPLE_MAX = 80
    private const val GOOD_SAMPLE = 25

    /** Troca todos os rótulos de uma vez só: "Falante A" não pega "Falante AB" e trocar A por B e B por A funciona. Nome vazio mantém o rótulo. */
    fun apply(text: String, names: Map<String, String>): String {
        val map = clean(names)
        if (text.isEmpty() || map.isEmpty()) return text
        val keys = map.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        val re = Regex("(?<![\\p{L}\\p{N}])(?:$keys)(?![\\p{L}\\p{N}])")
        return re.replace(text) { map.getValue(it.value) }
    }

    /** Nome sem espaços nas pontas e no máximo [MAX_NAME] letras; vazio vira nulo. */
    fun sanitize(name: String): String? = name.trim().take(MAX_NAME).trim().ifEmpty { null }

    /** Só o que vale: rótulo conhecido e nome não vazio. */
    private fun clean(names: Map<String, String>): Map<String, String> =
        names.mapNotNull { (k, v) -> v.trim().takeIf { it.isNotEmpty() && k.isNotBlank() }?.let { k to it } }.toMap()

    /** Falantes distintos (sem "Voz"), do que mais falou para o que menos falou. */
    fun speakers(segments: List<Segment>, names: Map<String, String> = emptyMap()): List<SpeakerInfo> {
        val clean = clean(names)
        return segments.filter { it.speaker != NO_SPEAKER && it.speaker.isNotBlank() }.groupBy { it.speaker }.map { (label, list) ->
            val sample = (list.firstOrNull { it.text.trim().length >= GOOD_SAMPLE } ?: list.maxByOrNull { it.text.length })!!.text.trim()
            SpeakerInfo(
                label, clean[label] ?: label, list.sumOf { (it.endMs - it.startMs).coerceAtLeast(0) },
                if (sample.length > SAMPLE_MAX) sample.take(SAMPLE_MAX).trimEnd() + "…" else sample,
            )
        }.sortedByDescending { it.speakMs }
    }

    /** "42 min"; abaixo de um minuto, em segundos. */
    fun speakTime(ms: Long): String = if (ms < 60_000) "${(ms / 1000).coerceAtLeast(0)} s" else "${(ms + 30_000) / 60_000} min"

    /** O cartão "Quem falou" só existe com 2 ou mais falantes distintos. */
    fun canName(segments: List<Segment>): Boolean = speakers(segments).size >= 2

    /** Mostrar o aviso "Quem são essas pessoas?": relatório pronto há pouco, 2+ falantes e nenhum nome editado. */
    fun shouldAsk(rec: Recording, segments: List<Segment>, enabled: Boolean, now: Long, windowMs: Long = 24 * 3_600_000L): Boolean =
        enabled && rec.status == Status.READY && rec.speakerNames.isEmpty() &&
            (rec.readyAt?.let { now - it in 0..windowMs } ?: false) && canName(segments)

    /** Grava os nomes (já limpos) e avisa quem sincroniza o Drive só se a gravação já tem Doc lá. */
    suspend fun save(repo: RecordingRepository, id: Long, names: Map<String, String>, onDriveStale: (Long) -> Unit): Recording? {
        val rec = repo.get(id) ?: return null
        val cleaned = names.mapNotNull { (k, v) -> sanitize(v)?.let { k to it } }.toMap()
        val saved = rec.copy(speakerNames = cleaned)
        repo.update(saved)
        if (saved.driveDocId != null) onDriveStale(id)
        return saved
    }
}

fun Segment.withNames(names: Map<String, String>): Segment =
    if (names.isEmpty()) this else copy(speaker = SpeakerNames.apply(speaker, names), text = SpeakerNames.apply(text, names))

fun List<Segment>.withNames(names: Map<String, String>): List<Segment> = if (names.isEmpty()) this else map { it.withNames(names) }

fun Item.withNames(names: Map<String, String>): Item = copy(
    texto = SpeakerNames.apply(texto, names), falante = falante?.let { SpeakerNames.apply(it, names) },
    responsavel = responsavel?.let { SpeakerNames.apply(it, names) }, prazo = prazo?.let { SpeakerNames.apply(it, names) },
)

/** Relatório com os nomes no lugar dos rótulos: itens, ata, resumo, deliberações, responsáveis e mapa. Participantes repetidos viram um só. */
fun Report.withNames(names: Map<String, String>): Report {
    if (names.isEmpty()) return this
    fun s(t: String) = SpeakerNames.apply(t, names)
    fun l(list: List<Item>) = list.map { it.withNames(names) }
    return copy(
        titulo = s(titulo), resumo = s(resumo), tarefas = l(tarefas),
        analise = analise.copy(
            insights = l(analise.insights), riscos = l(analise.riscos), pendencias = l(analise.pendencias), recomendacoes = l(analise.recomendacoes),
            justificativaChance = analise.justificativaChance?.let(::s),
        ),
        ata = ata.copy(
            participantes = ata.participantes.map(::s).distinct(), pauta = ata.pauta.map(::s),
            deliberacoes = l(ata.deliberacoes), encaminhamentos = l(ata.encaminhamentos),
        ),
        mapaMarkdown = s(mapaMarkdown),
    )
}
