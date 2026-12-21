package com.plad.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TranscriptParserTest {
    private fun parse(s: String, o: TranscriptParser.Options = TranscriptParser.Options()) = TranscriptParser.parse(s, o)

    @Test fun speakerLines() {
        val s = parse("Bruno: Bom dia, pessoal.\nMaria: Bom dia!\nBruno: Vamos começar.")
        assertEquals(listOf("Bruno", "Maria", "Bruno"), s.map { it.speaker })
        assertEquals("Bom dia, pessoal.", s[0].text)
        assertMonotonic(s)
    }

    @Test fun timedLines() {
        val s = parse("[00:12:03] Ana: Primeira fala.\n[00:12:30] Beto: Segunda fala.\n[00:13:00] Ana: Terceira.")
        assertEquals(listOf(723_000L, 750_000L, 780_000L), s.map { it.startMs })
        assertTrue(s[0].endMs <= s[1].startMs)   // termina antes (ou quando) o próximo começa
        assertEquals("Ana", s[2].speaker)
    }

    @Test fun timeAfterNameAndShortClock() {
        val s = parse("Ana [12:03]: Oi.\nBeto (12:40): Olá.\n(13:10) Ana: Tchau.")
        assertEquals(listOf(723_000L, 760_000L, 790_000L), s.map { it.startMs })
        assertEquals(listOf("Ana", "Beto", "Ana"), s.map { it.speaker })
    }

    @Test fun srtBlocks() {
        val srt = "1\n00:00:01,000 --> 00:00:04,500\nAna: Olá a todos.\n\n2\n00:00:05,000 --> 00:00:08,000\nBeto: Oi,\ntudo bem?\n"
        val s = parse(srt)
        assertEquals(2, s.size)
        assertEquals(1000L, s[0].startMs); assertEquals(4500L, s[0].endMs)
        assertEquals("Beto", s[1].speaker); assertEquals("Oi, tudo bem?", s[1].text)
    }

    @Test fun vttWithVoiceTagsAndHeader() {
        val vtt = "WEBVTT\n\nNOTE comentário\n\ncue1\n00:01.000 --> 00:03.000\n<v Carla>Bom dia <b>time</b></v>\n\n00:03.500 --> 00:05.000\nsem falante\n"
        val s = parse(vtt)
        assertEquals(2, s.size)
        assertEquals("Carla", s[0].speaker); assertEquals("Bom dia time", s[0].text)
        assertEquals(SpeakerNames.NO_SPEAKER, s[1].speaker); assertEquals(3500L, s[1].startMs)
    }

    @Test fun flowingTextIsOneVoiceWithSyntheticMonotonicTimes() {
        val s = parse("Esta é uma ideia solta sobre o projeto.\n\nOutro parágrafo com mais coisas para lembrar depois.")
        assertEquals(setOf(SpeakerNames.NO_SPEAKER), s.map { it.speaker }.toSet())
        assertEquals(2, s.size)
        assertEquals(0L, s[0].startMs); assertEquals(s[0].endMs, s[1].startMs)
        assertTrue(s[1].endMs > s[1].startMs)
        assertMonotonic(s)
    }

    @Test fun longParagraphIsSplitAtSentences() {
        val p = (1..40).joinToString(" ") { "Frase número $it termina aqui." }
        val s = parse(p, TranscriptParser.Options(chunkChars = 200))
        assertTrue(s.size > 3); assertTrue(s.all { it.text.length <= 200 }); assertTrue(s.all { it.text.endsWith(".") })
        assertMonotonic(s)
    }

    @Test fun charsPerSecondControlsSyntheticDuration() {
        val slow = parse("a".repeat(100), TranscriptParser.Options(charsPerSecond = 10)).single()
        val fast = parse("a".repeat(100), TranscriptParser.Options(charsPerSecond = 50)).single()
        assertEquals(10_000L, slow.endMs); assertEquals(2_000L, fast.endMs)
    }

    @Test fun continuationLinesJoinPreviousSegment() {
        val s = parse("Ana: começo da fala\ncontinua aqui\n\nBeto: outra")
        assertEquals(2, s.size); assertEquals("começo da fala continua aqui", s[0].text)
    }

    @Test fun markdownDecoration() {
        val s = parse("# Reunião\n\n**Ana:** fala em negrito\n- **Beto:** item de lista\n---\n")
        assertEquals(listOf("Ana", "Beto"), s.map { it.speaker }); assertEquals("fala em negrito", s[0].text)
    }

    @Test fun notASpeakerWhenPrefixLooksLikeText() {
        val s = parse("importante: isso não é falante\nHoje às 14:30 foi a reunião.")
        assertEquals(setOf(SpeakerNames.NO_SPEAKER), s.map { it.speaker }.toSet())
    }

    @Test fun mixedExplicitAndMissingTimesStayMonotonic() {
        val s = parse("[00:10] Ana: um\nBeto: dois\n[00:05] Ana: voltou no tempo")
        assertMonotonic(s); assertEquals(10_000L, s[0].startMs); assertTrue(s[2].startMs >= s[1].startMs)
    }

    @Test fun emptyAndGarbageDoNotBreak() {
        assertEquals(emptyList(), parse(""))
        assertEquals(emptyList(), parse("   \n\n \t "))
        assertEquals(emptyList(), parse("\u0000\u0001\u0002"))
        assertEquals(emptyList(), parse("WEBVTT\n\n"))
        assertEquals(emptyList(), parse("---\n===\n"))
        parse("00:00:01,000 --> \n\n-->\n::::\n[]\n: :\n" + "x".repeat(5000)).forEach { assertTrue(it.endMs >= it.startMs) }
    }

    @Test fun durationIsLastEnd() {
        assertEquals(0L, TranscriptParser.durationMs(emptyList()))
        assertEquals(4500L, TranscriptParser.durationMs(parse("00:00:01,000 --> 00:00:04,500\nolá")))
    }

    private fun assertMonotonic(s: List<Segment>) {
        s.forEachIndexed { i, x -> assertTrue(x.endMs >= x.startMs, "fim<início em $i"); if (i > 0) assertTrue(x.startMs >= s[i - 1].startMs, "início voltou em $i") }
    }
}
