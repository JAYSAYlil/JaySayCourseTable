package com.jaysay.coursetable

import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.data.preferences.AppPreferences
import com.jaysay.coursetable.data.repository.CourseRepository
import com.jaysay.coursetable.data.repository.TableData
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TableDeletionTest {
    @get:Rule val files = TemporaryFolder()

    private fun state(active: Int, vararg names: String) = MainUiState(
        tables = names.map { TableData.placeholder(it.removePrefix("#")).copy(archived = it.startsWith("#")) },
        preferences = AppPreferences(activeTableIndex = active),
        activeTableIndex = active, currentWeek = 7, isLoading = false,
        pendingViewModes = mapOf(active to ScheduleViewMode.DAY)
    )

    private fun verify(old: MainUiState, index: Int, survivor: Int) {
        val next = old.afterDeleting(index)
        assertEquals(old.tables.filterIndexed { i, _ -> i != index }, next.tables)
        assertSame(old.tables[survivor], next.tables[next.activeTableIndex])
        assertSame(old.tableKeys[survivor], next.tableKeys[next.activeTableIndex])
        assertEquals(next.activeTableIndex, next.preferences.activeTableIndex)
        if (index == old.activeTableIndex) assertTrue(next.pendingViewModes.isEmpty())
        else assertEquals(mapOf(next.activeTableIndex to ScheduleViewMode.DAY), next.pendingViewModes)
        if (index != old.activeTableIndex) assertEquals(old.currentWeek, next.currentWeek)
    }

    @Test fun previousLiveWinsEvenWithLaterTables() {
        verify(state(1, "A", "B", "C"), 1, 0)
        verify(state(2, "A", "#B", "C", "D"), 2, 0)
        verify(state(3, "A", "B", "#C", "D"), 3, 1)
    }

    @Test fun fallsForwardOnlyWithoutPreviousLive() {
        verify(state(0, "A", "B", "C"), 0, 1)
        verify(state(1, "#A", "B", "#C", "D", "E"), 1, 3)
    }

    @Test fun deletingAnotherTablePreservesSelectionAndWeek() {
        verify(state(2, "A", "B", "C"), 0, 2)
        verify(state(0, "A", "B", "C"), 2, 0)
        verify(state(1, "#A", "A"), 0, 1)
        verify(state(1, "A", "A", "A"), 0, 1)
    }

    @Test fun rejectsLastLiveEvenWithArchives() {
        for (old in listOf(state(0, "A"), state(1, "#A", "B", "#C"))) {
            assertThrows(IllegalStateException::class.java) { old.afterDeleting(old.activeTableIndex) }
        }
    }

    @Test fun failedPreferenceWriteRollsBackAndRetryPublishesExactPair() = runBlocking {
        val dir = files.newFolder()
        val repo = CourseRepository(dir)
        val old = state(2, "A", "#B", "C", "D")
        repo.saveTogether(old.tables, old.preferences)
        val next = old.afterDeleting(2)
        val blocker = dir.resolve("preferences.json.tmp")
        assertTrue(blocker.mkdir())
        assertThrows(java.io.IOException::class.java) {
            runBlocking { repo.saveTogether(next.tables, next.preferences) }
        }
        assertEquals(old.tables to old.preferences, repo.loadPair())
        assertTrue(blocker.delete())
        repo.saveTogether(next.tables, next.preferences)
        assertEquals(next.tables to next.preferences, repo.loadPair())
        assertEquals(next.tables to next.preferences, CourseRepository(dir).loadPair())
    }
}
