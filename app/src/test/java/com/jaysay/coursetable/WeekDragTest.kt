package com.jaysay.coursetable

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.jaysay.coursetable.data.model.*
import com.jaysay.coursetable.data.preferences.PeriodTime
import com.jaysay.coursetable.ui.screen.*
import org.junit.Assert.*
import org.junit.Test

class WeekDragTest {
    private val course = Course("id", "Math", "A", "Science", 3f, listOf(1, 3, 5), 3, 3, 4,
        "Tutor", "101", "", "", false, "", 3, "Notes", "series", CourseReminderMode.ENABLED, 15, true)
    private val tops = buildPeriodOffsets(List(10) { PeriodTime("08:00", "08:45") }, 106.dp)
        .dropLast(1).map { it.value }
    private fun slot(horizontal: Int, vertical: Int, scroll: Int = 0, days: Int = 7, span: Int = 2) =
        resolveSlot(Offset(horizontal.toFloat(), vertical.toFloat()), Rect(0f, 0f, 400f, 600f), scroll.toFloat(),
            (1..days).map { DayColumn(it, 46f + (it - 1) * 50, 46f + it * 50) }, tops, 106f, span)

    @Test fun mapsMeasuredColumnsHeadersAndScrolledRows() {
        assertEquals(1, slot(46, 20)?.day)
        assertEquals(5, slot(295, 20, days = 5)?.day)
        assertNull(slot(296, 20, days = 5))
        assertEquals(7, slot(395, 20)?.day)
        assertNull(slot(396, 20))
        assertNull(slot(45, 20))
        assertNull(slot(60, 19))
        assertNull(slot(60, 444))
        assertNull(slot(60, 507, 400))
        assertEquals(MoveSlot(4, 5, 6, Rect(196f, 464f, 246f, 676f)), slot(210, 64, 400))
        assertEquals(9, slot(210, 508, 400)?.start)
        assertEquals(570f, slot(210, 338)?.bounds?.bottom)
    }

    @Test fun rejectsOriginalOffscreenOverrunAndBlockedRecords() {
        assertNull(slot(150, 232)!!.move(course))
        assertNull(slot(150, -1, 400))
        assertNull(slot(150, 600, 100))
        assertNull(slot(150, 514, 500))
        assertEquals(10, slot(150, 514, 500, span = 1)?.end)
        assertNull(slot(150, 520, 600, span = 1))
        assertEquals(R.string.course_move_read_only, moveBlockReason(true, false))
        assertEquals(R.string.course_move_makeup, moveBlockReason(false, true))
        assertNull(moveBlockReason(false, false))
    }

    @Test fun currentWeekKeepsMetadataAndOtherWeeksAndSupportsUndo() {
        val before = listOf(course)
        val moved = slot(210, 464)!!.move(course)!!.forSeriesEdit(before)
        val change = CourseChange(before, 3, moved, CourseEditScope.CURRENT_WEEK)
        val after = change.applyTo(before)
        assertEquals(course.copy(dayOfWeek = 4, startPeriod = 5, endPeriod = 6, weeks = listOf(3)),
            after.single { 3 in it.weeks })
        assertEquals(course.copy(weeks = listOf(1, 5)), after.single { 1 in it.weeks })
        assertEquals(before, CourseSeriesUndo.capture(before, after, course.seriesKey).restore(after))
    }

    @Test fun splitSeriesChecksOnlyAffectedWeeksAndNeverItself() {
        val records = listOf(course.copy(weeks = listOf(1, 3)), course.copy(weeks = listOf(5)))
        val moved = slot(150, 338)!!.move(records.first())!!.forSeriesEdit(records)
        val other = course.copy(courseId = "second", seriesId = "other", courseName = "English", weeks = listOf(1, 5))
        val before = records + other
        fun change(scope: CourseEditScope) = CourseChange(before, 3, moved, scope)
        fun conflicts(change: CourseChange) = CourseImportAnalyzer.findConflicts(change.comparison, change.candidate)
        assertTrue(conflicts(change(CourseEditScope.CURRENT_WEEK)).isEmpty())
        val onward = change(CourseEditScope.FROM_CURRENT_WEEK)
        assertEquals(listOf(5), conflicts(onward).single().overlappingWeeks.toList())
        assertEquals(listOf(3, 5), onward.candidate.weeks)
        assertEquals(3, onward.applyTo(before).occurrence("series", null, 1)?.startPeriod)
        assertEquals(4, onward.applyTo(before).occurrence("series", null, 5)?.startPeriod)
        val all = change(CourseEditScope.ALL_WEEKS)
        assertEquals(listOf(1, 5), conflicts(all).single().overlappingWeeks.toList())
        assertEquals(listOf(moved, other), all.applyTo(before))
    }
}
