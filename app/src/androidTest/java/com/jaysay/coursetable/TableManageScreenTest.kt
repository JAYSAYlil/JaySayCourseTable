package com.jaysay.coursetable

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import com.jaysay.coursetable.data.backup.BackupData
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.data.preferences.AppPreferences
import com.jaysay.coursetable.data.repository.CourseRepository
import com.jaysay.coursetable.data.repository.TableData
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TableManageScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private var original: BackupData? = null

    @After fun restoreFixture() {
        val snapshot = original ?: return
        val job = rule.runOnIdle {
            ViewModelProvider(rule.activity)[MainViewModel::class.java].restoreBackup(snapshot, {}, { throw it })
        }
        runBlocking { job.join() }
    }

    private fun label(id: Int) = rule.activity.getString(id)

    private fun openTables(active: Int, vararg names: String): MainViewModel {
        val model = rule.runOnIdle { ViewModelProvider(rule.activity)[MainViewModel::class.java] }
        rule.waitUntil(5000) { !model.state.isLoading }
        original = rule.runOnIdle { check(!model.state.isReadOnly); model.backupSnapshot() }
        val tables = names.map { TableData.placeholder(it.removePrefix("#")).copy(archived = it.startsWith("#")) }
        val job = rule.runOnIdle {
            model.restoreBackup(BackupData(tables, AppPreferences(activeTableIndex = active)), {})
        }
        runBlocking { job.join() }
        rule.onNodeWithContentDescription(label(R.string.overview_switch_table)).performClick()
        rule.onNodeWithTag("page-TABLE_MANAGE").assertIsDisplayed()
        return model
    }

    private fun more(index: Int) {
        rule.onAllNodes(hasContentDescription(label(R.string.overview_more_actions)) and
            hasAnyAncestor(hasTestTag("page-TABLE_MANAGE")))[index].performScrollTo().performClick()
    }

    private fun delete(model: MainViewModel, index: Int, expected: String) {
        val old = model.state.tables
        val remaining = old.filterIndexed { i, _ -> i != index }
        more(index)
        rule.onNodeWithText(label(R.string.table_delete)).performClick()
        rule.onNodeWithText(label(R.string.table_delete_confirm)).performClick()
        rule.waitUntil(5000) { model.state.tables.size == remaining.size }
        rule.onNodeWithText(label(R.string.table_delete_confirm)).assertDoesNotExist()
        rule.onNodeWithTag("page-TABLE_MANAGE").assertIsDisplayed()
        val state = rule.runOnIdle { model.state }
        assertEquals(remaining, state.tables)
        assertEquals(state.tables to state.preferences, runBlocking { CourseRepository(rule.activity).loadPair() })
        assertEquals(state.activeTableIndex, state.preferences.activeTableIndex)
        rule.onNodeWithText(old[index].name).assertDoesNotExist()
        assertEquals(expected, state.activeTable.name)
        rule.onNodeWithText(expected).assertIsSelected()
    }

    @Test fun queuedWritesResolveOriginalTargetsAcrossDelete() {
        val model = openTables(1, "A", "B", "C")
        val jobs = rule.runOnIdle {
            val first = model.deleteTable(0)
            model.setScheduleViewMode(ScheduleViewMode.DAY)
            listOf(first, model.deleteTable(0), model.renameTable(1, "Renamed"), model.selectTable(2))
        }
        runBlocking { jobs.forEach { it.join() } }
        val state = rule.runOnIdle { model.state }
        assertEquals(listOf("Renamed", "C"), state.tables.map { it.name })
        assertEquals("C", state.activeTable.name)
        assertEquals(ScheduleViewMode.DAY, state.tables[0].viewMode)
        assertEquals(ScheduleViewMode.WEEK, state.tables[1].viewMode)
        assertEquals(emptyMap<Int, ScheduleViewMode>(), state.pendingViewModes)
        assertEquals(state.tables to state.preferences, runBlocking { CourseRepository(rule.activity).loadPair() })
    }

    @Test fun cancelDoesNotDeleteOrChangeSelection() {
        val model = openTables(1, "A", "B")
        more(1)
        rule.onNodeWithText(label(R.string.table_delete)).performClick()
        rule.onNodeWithText(label(R.string.table_cancel)).performClick()
        rule.onNodeWithText("B").assertIsSelected()
        assertEquals(2, model.state.tables.size)
    }

    @Test fun lastLiveIsRefusedEvenIfCalledDirectly() {
        val model = openTables(1, "#A", "B", "#C")
        val before = model.state
        var error: Throwable? = null
        val job = rule.runOnIdle { model.deleteTable(1) { error = it } }
        runBlocking { job.join() }
        assertTrue(error is LastLiveTableException)
        assertEquals(before, model.state)
        assertEquals(before.tables to before.preferences, runBlocking { CourseRepository(rule.activity).loadPair() })
        rule.onNodeWithText("B").assertIsSelected()
    }

    @Test fun selectedMiddleChoosesPrevious() {
        delete(openTables(1, "A", "B", "C"), 1, "A")
    }

    @Test fun selectedLastChoosesPrevious() {
        delete(openTables(2, "A", "B", "C"), 2, "B")
    }

    @Test fun selectedMiddleChoosesPreviousAcrossArchives() {
        delete(openTables(2, "A", "#B", "C", "D"), 2, "A")
    }

    @Test fun selectedFirstChoosesNextAndProtectsLastLiveTable() {
        val model = openTables(1, "#A", "B", "C")
        delete(model, 1, "C")
        more(1)
        rule.onNodeWithText(label(R.string.table_delete)).assertDoesNotExist()
    }

    @Test fun removingAnEarlierRowKeepsSelectionAndRenameDraft() {
        val model = openTables(2, "A", "B", "C")
        rule.onAllNodesWithContentDescription(label(R.string.table_edit))[1].performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("Draft")
        delete(model, 0, "C")
        rule.onNodeWithText("Draft").assertExists()
        rule.onNodeWithText("B").assertDoesNotExist()
    }
}
