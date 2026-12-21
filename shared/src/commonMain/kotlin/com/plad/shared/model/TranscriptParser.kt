package com.plad.shared.model

/**
 * Lê uma transcrição em TEXTO vinda de outro app (Wispr Flow, .txt, .md, .srt, .vtt) e devolve os trechos. Puro: sem IA, sem Android.
 *
 * Formatos reconhecidos:
 *  - blocos SRT/VTT com `00:00:01,000 --> 00:00:04,000` (o cabeçalho WEBVTT, NOTE e STYLE são ignorados; `<v Nome>` vira o falante);
 *  - linhas `Nome: fala`, `[00:12:03] Nome: fala`, `Nome [12:03]: fala` e `12:03 - fala`;
 *  - texto corrido: um único falante [SpeakerNames.NO_SPEAKER] ("Voz"), um trecho por parágrafo.
 *
 * Tempos: os que vierem no texto valem. Os que faltam são sintéticos e sempre crescentes: cada trecho começa onde o anterior
 * terminou e dura `letras / charsPerSecond` (mínimo 1 s); sem nenhum horário, tudo parte de 0. Um horário explícito nunca volta no tempo.
 * Entrada vazia ou sem texto aproveitável devolve lista vazia, nunca lança.
 */
object TranscriptParser {
    /** Ajustes da leitura (vêm de ImportSettings). */
    data class Options(val charsPerSecond: Int = 15, val chunkChars: Int = 400)

    private const val MAX_NAME_WORDS = 3
    private const val MIN_SEGMENT_MS = 1_000L
    private const val TS = """(?:\d{1,2}:)?\d{1,2}:\d{2}(?:[.,]\d{1,3})?"""
    private val cue = Regex("""($TS)\s*-->\s*($TS)""")
    private val leadTime = Regex("""^[\[(]?($TS)[\])]?\s*[-–—]?\s*""")
    private val NAME = """\p{L}[\p{L}\p{N} .'_-]{0,38}?"""
    // Nome e horário, em qualquer ordem: "Nome:", "Nome [12:03]:", "(12:03) Nome:"
    private val nameAfterTime = Regex("""^($NAME)\s*:\s+(\S.*)$""")
    private val nameThenTime = Regex("""^($NAME)\s*[\[(]($TS)[\])]\s*:\s*(.*)$""")
    private val voiceTag = Regex("""^<v(?:\.[^ >]*)?\s+([^>]+)>""")
    private val tags = Regex("""</?[a-zA-Z][^>]*>""")
    private val sentenceEnd = Regex("""(?<=[.!?…])\s+""")

    private class Raw(val speaker: String, var text: String, val start: Long?, val end: Long?)

    fun parse(input: String, options: Options = Options()): List<Segment> {
        val text = input.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').filter { it == '\n' || it == '\t' || !it.isISOControl() }
        if (text.isBlank()) return emptyList()
        val body = if (text.trimStart().startsWith("WEBVTT")) text.trimStart().substringAfter('\n', "") else text
        val raws = if (cue.containsMatchIn(body)) cues(body) else lines(body, options)
        return timed(raws.filter { it.text.isNotBlank() }, options)
    }

    /** Duração estimada: o fim do último trecho. */
    fun durationMs(segments: List<Segment>): Long = segments.maxOfOrNull { it.endMs } ?: 0L

    // ---- SRT / VTT ----
    private fun cues(text: String): List<Raw> = text.split(Regex("\n\\s*\n")).mapNotNull { block ->
        val ls = block.lines()
        val i = ls.indexOfFirst { cue.containsMatchIn(it) }
        if (i < 0) return@mapNotNull null    // WEBVTT, NOTE, STYLE, números soltos
        val m = cue.find(ls[i])!!
        val body = ls.drop(i + 1).joinToString(" ") { it.trim() }.trim()
        val voice = voiceTag.find(body)?.groupValues?.get(1)?.trim()
        val clean = clean(body.replace(tags, ""))
        val (name, said) = if (voice != null) voice to clean else splitName(clean)
        Raw(speaker(name), said, ms(m.groupValues[1]), ms(m.groupValues[2]))
    }

    // ---- linhas "Nome: fala", com ou sem horário, ou texto corrido ----
    private fun lines(text: String, o: Options): List<Raw> {
        val out = mutableListOf<Raw>()
        var last = NO_SPEAKER
        var contiguous = false        // a linha anterior era um trecho: sem linha em branco no meio, a fala continua nele
        for (line in text.lines()) {
            val l = clean(line)
            if (l.isEmpty() || l.all { it == '-' || it == '=' || it == '*' || it == '_' }) { contiguous = false; continue }
            if (line.trimStart().startsWith("#") && !leadTime.containsMatchIn(l)) { contiguous = false; continue }   // título markdown
            var rest = l
            var start: Long? = null
            var name: String? = null
            nameThenTime.find(rest)?.let { m ->
                if (validName(m.groupValues[1])) { name = m.groupValues[1]; start = ms(m.groupValues[2]); rest = m.groupValues[3] }
            }
            if (name == null) {
                leadTime.find(rest)?.let { start = ms(it.groupValues[1]); rest = rest.substring(it.range.last + 1) }
                nameAfterTime.find(rest)?.let { m -> if (validName(m.groupValues[1])) { name = m.groupValues[1]; rest = m.groupValues[2] } }
            }
            rest = rest.trim()
            if (rest.isEmpty()) continue
            val prev = out.lastOrNull()
            if (name == null && start == null && contiguous && prev != null) { prev.text = prev.text + " " + rest; continue }   // continuação
            if (name != null) last = speaker(name)
            out += Raw(last, rest, start, null)
            contiguous = true
        }
        return out.flatMap { split(it, o.chunkChars) }
    }

    /** Parágrafos grandes viram vários trechos, cortados no fim das frases. */
    private fun split(r: Raw, max: Int): List<Raw> {
        if (r.text.length <= max) return listOf(r)
        val parts = mutableListOf<String>()
        var cur = StringBuilder()
        for (s in r.text.split(sentenceEnd)) {
            if (cur.isNotEmpty() && cur.length + s.length + 1 > max) { parts += cur.toString(); cur = StringBuilder() }
            if (s.length > max) { s.chunked(max).forEach { parts += it }; continue }   // frase sem pontuação: corta no limite
            if (cur.isNotEmpty()) cur.append(' ')
            cur.append(s)
        }
        if (cur.isNotEmpty()) parts += cur.toString()
        return parts.mapIndexed { i, t -> Raw(r.speaker, t, if (i == 0) r.start else null, null) }
    }

    // ---- tempos ----
    private fun timed(raws: List<Raw>, o: Options): List<Segment> {
        val cps = o.charsPerSecond.coerceAtLeast(1)
        var cursor = 0L
        var lastStart = 0L
        return raws.mapIndexed { i, r ->
            val start = (r.start ?: cursor).coerceAtLeast(lastStart)
            val est = (r.text.length * 1000L / cps).coerceAtLeast(MIN_SEGMENT_MS)
            var end = (r.end ?: (start + est)).coerceAtLeast(start)
            // sem fim explícito, o trecho acaba onde o próximo horário explícito começa (se for antes do estimado)
            if (r.end == null) raws.getOrNull(i + 1)?.start?.let { n -> if (n > start && n < end) end = n }
            lastStart = start; cursor = end
            Segment(0, r.speaker, start, end, r.text)
        }
    }

    // ---- utilitários ----
    private fun clean(s: String) = s.trim().replace("**", "").replace("__", "").removePrefix(">").trim().removePrefix("- ").removePrefix("* ").trim()

    private fun speaker(name: String?): String = name?.let { SpeakerNames.sanitize(it) } ?: NO_SPEAKER

    private const val NO_SPEAKER = SpeakerNames.NO_SPEAKER

    /** "Nome: fala" solto (nas legendas). */
    private fun splitName(s: String): Pair<String?, String> {
        val m = nameAfterTime.find(s)
        return if (m != null && validName(m.groupValues[1])) m.groupValues[1] to m.groupValues[2].trim() else null to s
    }

    /** Evita tratar "Importante: x" ou "hoje: x" como falante: no máximo 3 palavras e começa com letra maiúscula. */
    private fun validName(n: String): Boolean {
        val t = n.trim()
        return t.isNotEmpty() && t.first().isUpperCase() && t.split(' ').count { it.isNotEmpty() } <= MAX_NAME_WORDS
    }

    /** "00:12:03" ou "12:03" (min:s), com fração `,` ou `.`. */
    internal fun ms(t: String): Long {
        val (clock, frac) = t.replace(',', '.').let { it.substringBefore('.') to it.substringAfter('.', "") }
        val p = clock.split(':').map { it.toLongOrNull() ?: 0L }
        val sec = when (p.size) { 3 -> p[0] * 3600 + p[1] * 60 + p[2]; 2 -> p[0] * 60 + p[1]; else -> 0L }
        val msPart = frac.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return sec * 1000 + msPart
    }
}
