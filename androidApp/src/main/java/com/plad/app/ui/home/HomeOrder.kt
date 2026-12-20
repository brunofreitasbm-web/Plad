package com.plad.app.ui.home

import com.plad.shared.model.Recording
import com.plad.shared.model.Status

/** Filtros da lista: tudo o que não está arquivado, só as favoritas, ou só as arquivadas. */
enum class HomeFilter(val label: String) { ALL("Todas"), STARRED("Favoritas"), ARCHIVED("Arquivadas") }

/** Ações de uma gravação na lista (gesto, menu de toque longo e TalkBack). */
enum class RowAction { PIN, STAR, ARCHIVE, SAVE, DELETE }

/** Fixadas primeiro, depois as mais recentes; o resto da ordem (empate) segue o id, para a lista não pular. */
private val homeOrder = compareByDescending<Recording> { it.pinned }.thenByDescending { it.startedAt }.thenByDescending { it.id }

/** Aplica o filtro e a ordem. Arquivadas só aparecem em [HomeFilter.ARCHIVED]. */
fun orderRecordings(recs: List<Recording>, filter: HomeFilter = HomeFilter.ALL): List<Recording> =
    recs.filter {
        when (filter) {
            HomeFilter.ALL -> !it.archived
            HomeFilter.STARRED -> it.starred && !it.archived
            HomeFilter.ARCHIVED -> it.archived
        }
    }.sortedWith(homeOrder)

/** Os chips só aparecem se houver algo a filtrar; "Todas" vem sempre junto. */
fun availableFilters(recs: List<Recording>): List<HomeFilter> {
    val extra = listOfNotNull(
        HomeFilter.STARRED.takeIf { recs.any { it.starred && !it.archived } },
        HomeFilter.ARCHIVED.takeIf { recs.any { it.archived } },
    )
    return if (extra.isEmpty()) emptyList() else listOf(HomeFilter.ALL) + extra
}

/** Gravação em andamento ou na fila do processamento não se apaga por gesto. */
fun canDeleteByGesture(status: Status): Boolean = status == Status.READY || status == Status.ERROR || status == Status.RECORDED

/** Ações do menu, na ordem; "Salvar" só para relatório pronto. */
fun rowActions(r: Recording): List<RowAction> = buildList {
    add(RowAction.PIN); add(RowAction.STAR); add(RowAction.ARCHIVE)
    if (r.status == Status.READY) add(RowAction.SAVE)
    add(RowAction.DELETE)
}

fun RowAction.label(r: Recording): String = when (this) {
    RowAction.PIN -> if (r.pinned) "Desafixar" else "Fixar"
    RowAction.STAR -> if (r.starred) "Desfavoritar" else "Favoritar"
    RowAction.ARCHIVE -> if (r.archived) "Desarquivar" else "Arquivar"
    RowAction.SAVE -> "Salvar"
    RowAction.DELETE -> "Apagar"
}

/** Valor do ajuste (ui.swipeRight/ui.swipeLeft) -> ação; "none" e valores desconhecidos não fazem nada. */
fun swipeAction(value: String): RowAction? = when (value) {
    "pin" -> RowAction.PIN
    "delete" -> RowAction.DELETE
    "archive" -> RowAction.ARCHIVE
    "star" -> RowAction.STAR
    else -> null
}
