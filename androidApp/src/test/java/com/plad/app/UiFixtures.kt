package com.plad.app

import com.plad.shared.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

object UiFixtures {
    const val T0 = 1_766_240_000_000L   // 20/12/2025, só para ter uma data
    val ready = Recording(1, "Reunião com a Acme", T0, 88 * 60_000L, status = Status.READY)
    val transcribing = Recording(2, "", T0 - 3_600_000, 35 * 60_000L, status = Status.TRANSCRIBING)
    val analyzing = Recording(3, "Alinhamento semanal", T0 - 7_200_000, 20 * 60_000L, status = Status.ANALYZING)

    private fun i(t: String, m: Int, f: String) = Item(t, m, f)
    val report = Report(
        titulo = "Reunião com a Acme", resumo = "A Acme quer fechar ainda este mês, se o CPL ficar abaixo de R$ 20.",
        tarefas = listOf(Item("Enviar a proposta revisada", responsavel = "Bruno", prazo = "sexta")),
        analise = Analysis(
            foco = "vendas",
            insights = listOf(i("A Acme quer fechar ainda este mês se o CPL ficar abaixo de R$ 20", 12, "Marta"), i("Há espaço para vender o plano anual", 31, "Marta")),
            riscos = (1..7).map { i("Risco $it: o orçamento ainda depende da diretoria", 10 + it, "Marta") },
            pendencias = listOf(i("Confirmar o prazo de integração", 44, "Bruno")),
            recomendacoes = listOf(i("Abrir a próxima conversa com o caso de uso da concorrente", 50, "Plad")),
            chanceFechar = "media", justificativaChance = "Interesse claro, mas falta aprovação.",
        ),
        ata = Minutes(listOf("Marta", "Bruno"), listOf("Preço", "Prazo"), listOf(i("Fechar em janeiro", 40, "Marta")), listOf(Item("Enviar proposta", 55, "Bruno", "Bruno", "sexta"))),
        mapaMarkdown = "# Acme\n## Preço\n- CPL abaixo de R\$ 20\n## Prazo\n- Janeiro",
    )
    val segments = listOf(
        Segment(1, "Marta", 11 * 60_000L + 40_000, 11 * 60_000L + 55_000, "Se o CPL ficar abaixo de vinte reais, a gente fecha este mês."),
        Segment(1, "Bruno", 12 * 60_000L + 5_000, 12 * 60_000L + 20_000, "Combinado, eu volto com a proposta."),
    )
}

class FakeRecordings(initial: List<Recording> = listOf(UiFixtures.ready, UiFixtures.transcribing, UiFixtures.analyzing)) : RecordingRepository {
    val all = MutableStateFlow(initial)
    override suspend fun insert(r: Recording) = 0L
    override suspend fun update(r: Recording) {}
    override suspend fun delete(id: Long) { all.value = all.value.filter { it.id != id } }
    override suspend fun get(id: Long) = all.value.firstOrNull { it.id == id }
    override fun observeAll() = all
    override suspend fun saveSegments(recordingId: Long, segments: List<Segment>) {}
    override suspend fun segments(recordingId: Long) = UiFixtures.segments
    override suspend fun saveReport(recordingId: Long, report: Report) {}
    override suspend fun report(recordingId: Long): Report? = if (recordingId == 1L) UiFixtures.report else null
    override suspend fun addHighlight(h: Highlight) {}
    override suspend fun highlights(recordingId: Long) = emptyList<Highlight>()
    override suspend fun search(query: String, limit: Int) =
        if (query.contains("CPL", true)) listOf(SearchHit(1, 11 * 60_000L, "…fica abaixo de vinte reais, a gente fecha…")) else emptyList()
}

class FakeGlossary(initial: List<GlossaryEntry> = emptyList()) : GlossaryRepository {
    val entries = MutableStateFlow(initial)
    override suspend fun find(query: String, limit: Int) = entries.value.filter { it.term.contains(query, true) || it.variants.any { v -> v.contains(query, true) } }.take(limit)
    override suspend fun get(id: Long) = entries.value.firstOrNull { it.id == id }
    override suspend fun upsert(e: GlossaryEntry): Long {
        val id = if (e.id == 0L) (entries.value.maxOfOrNull { it.id } ?: 0) + 1 else e.id
        entries.value = entries.value.filter { it.id != id } + e.copy(id = id); return id
    }
    override suspend fun byStatus(s: TermStatus) = entries.value.filter { it.status == s }
    override suspend fun forContext(client: String?, area: String?, limit: Int) = byStatus(TermStatus.CONFIRMED)
    override fun observePending() = entries.map { l -> l.filter { it.status == TermStatus.SUGGESTED } }
    override suspend fun clear() { entries.value = emptyList() }
}
