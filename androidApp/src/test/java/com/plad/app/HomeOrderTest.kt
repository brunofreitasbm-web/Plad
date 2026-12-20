package com.plad.app

import com.plad.app.ui.home.*
import com.plad.shared.model.Recording
import com.plad.shared.model.Status
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomeOrderTest {
    private fun r(id: Long, at: Long, pinned: Boolean = false, archived: Boolean = false, starred: Boolean = false, status: Status = Status.READY) =
        Recording(id, "r$id", at, status = status, pinned = pinned, archived = archived, starred = starred)

    @Test fun pinnedFirstThenNewest() {
        val l = orderRecordings(listOf(r(1, 100), r(2, 300), r(3, 200, pinned = true), r(4, 50, pinned = true)))
        assertEquals(listOf(3L, 4L, 2L, 1L), l.map { it.id })
    }

    @Test fun archivedLeaveTheMainListAndShowInTheirFilter() {
        val recs = listOf(r(1, 100), r(2, 300, archived = true), r(3, 200, pinned = true, archived = true))
        assertEquals(listOf(1L), orderRecordings(recs).map { it.id })
        assertEquals(listOf(3L, 2L), orderRecordings(recs, HomeFilter.ARCHIVED).map { it.id })
    }

    @Test fun starredFilterSkipsArchived() {
        val recs = listOf(r(1, 100, starred = true), r(2, 300, starred = true, archived = true), r(3, 200))
        assertEquals(listOf(1L), orderRecordings(recs, HomeFilter.STARRED).map { it.id })
    }

    @Test fun chipsOnlyWhenThereIsSomethingToFilter() {
        assertTrue(availableFilters(listOf(r(1, 1), r(2, 2))).isEmpty())
        assertEquals(listOf(HomeFilter.ALL, HomeFilter.STARRED), availableFilters(listOf(r(1, 1, starred = true))))
        assertEquals(listOf(HomeFilter.ALL, HomeFilter.ARCHIVED), availableFilters(listOf(r(1, 1, archived = true))))
        assertEquals(HomeFilter.entries, availableFilters(listOf(r(1, 1, starred = true), r(2, 2, archived = true))))
    }

    @Test fun onlyFinishedOrRecordedCanBeDeletedByGesture() {
        assertTrue(listOf(Status.READY, Status.ERROR, Status.RECORDED).all(::canDeleteByGesture))
        assertFalse(listOf(Status.UPLOADING, Status.TRANSCRIBING, Status.LEARNING, Status.ANALYZING).any(::canDeleteByGesture))
    }

    @Test fun menuHasSaveOnlyWhenReadyAndLabelsFollowState() {
        assertTrue(RowAction.SAVE in rowActions(r(1, 1)))
        assertFalse(RowAction.SAVE in rowActions(r(1, 1, status = Status.ANALYZING)))
        assertEquals("Desafixar", RowAction.PIN.label(r(1, 1, pinned = true)))
        assertEquals("Favoritar", RowAction.STAR.label(r(1, 1)))
        assertEquals("Desarquivar", RowAction.ARCHIVE.label(r(1, 1, archived = true)))
    }

    @Test fun swipeSettingMapsToActions() {
        assertEquals(RowAction.PIN, swipeAction("pin")); assertEquals(RowAction.DELETE, swipeAction("delete"))
        assertEquals(RowAction.ARCHIVE, swipeAction("archive")); assertEquals(RowAction.STAR, swipeAction("star"))
        assertEquals(null, swipeAction("none")); assertEquals(null, swipeAction("lixo"))
    }
}
