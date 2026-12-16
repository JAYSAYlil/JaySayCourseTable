package com.jaysay.coursetable

import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.model.CourseSeriesOperations
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.ui.screen.CourseEditScope
import com.jaysay.coursetable.ui.screen.resolveWeekGroups
import com.jaysay.coursetable.data.model.ScheduleDateException
import com.jaysay.coursetable.data.model.ScheduleExceptionType
import com.jaysay.coursetable.util.TimeUtils
import org.junit.Assert.*
import org.junit.Test

class ParallelScheduleTest {
    private fun layout(width: Int, scale: Float = 1f, hide: Boolean = false) =
        scheduleLayout(width.toFloat(), scale, hide, ScheduleViewMode.WEEK)

    @Test fun breakpointsReserveSevenColumnsAndDivider() {
        assertEquals(PaneMode.SINGLE, layout(390).mode)
        assertEquals(PaneMode.SINGLE, layout(599).mode)
        assertEquals(PaneMode.SINGLE, layout(678).mode)
        assertEquals(PaneMode.LIST, layout(679).mode)
        assertEquals(398f, layout(720).leftWidth, 0f)
        assertEquals(PaneMode.LIST, layout(796).mode)
        assertEquals(PaneMode.GRIDS, layout(797).mode)
        assertEquals(PaneMode.GRIDS, layout(840).mode)
        assertEquals(639.5f, layout(1280).leftWidth, 0f)
    }

    @Test fun largeTypeAndHiddenGutterChangeThresholds() {
        assertEquals(PaneMode.LIST, layout(900, 1.3f).mode)
        assertEquals(PaneMode.SINGLE, layout(860, 1.3f).mode)
        assertEquals(PaneMode.SINGLE, layout(860, 1.5f).mode)
        assertEquals(PaneMode.SINGLE, layout(800, 1.3f).mode)
        assertEquals(PaneMode.GRIDS, layout(768, hide = true).mode)
        assertEquals(PaneMode.LIST, layout(768).mode)
        assertEquals(PaneMode.LIST, scheduleLayout(680f, 1f, false, ScheduleViewMode.WORK_WEEK).mode)
        assertEquals(PaneMode.SINGLE, scheduleLayout(1280f, 1f, false, ScheduleViewMode.DAY).mode)
    }

    @Test fun endDoesNotWrap() {
        assertEquals(13, previewWeek(12, 13))
        assertNull(previewWeek(13, 13))
    }

    private val course = Course("id", "original", "", "", 0f, (1..20).toList(), 1, 1, 2,
        "", "", "", "", false, "", seriesId = "series")

    @Test fun occurrenceSurvivesSplitAndDeleteWithoutFallingBackToLeftWeek() {
        val records = listOf(course)
        val change = CourseChange(records, 13, course.copy(courseName = "edited"), CourseEditScope.CURRENT_WEEK)
        assertEquals(listOf(13), change.candidate.weeks)
        assertFalse(13 in change.comparison.single().weeks)
        val saved = change.applyTo(records)
        assertEquals(change.candidate, saved.occurrence("series", course.uniqueKey, 13))
        assertEquals(course.copy(weeks = course.weeks - 13), saved.occurrence("series", null, 12))
        val remaining = CourseSeriesOperations.deleteWeek(saved, "series", 13)
        assertNull(remaining.occurrence("series", course.uniqueKey, 13))
        assertEquals(course.weeks - 13, remaining.single().weeks)
    }

    @Test fun bothPanesUseActualDatesForSuspensionsAndMakeups() {
        val start = "2026-09-02"
        val makeup = ScheduleDateException(date = TimeUtils.semesterDateOrNull(start, 13, 3)!!.toString(),
            type = ScheduleExceptionType.MAKEUP, makeupCourse = course)
        fun groups(week: Int) = resolveWeekGroups((1..7).toList(), mapOf(1 to listOf(course)), week,
            start, 20, setOf(13), listOf(makeup))
        assertEquals(course, groups(12).values.flatten().single().course)
        val entry = groups(13).values.flatten().single()
        assertTrue(entry.isMakeup)
        assertEquals(course.copy(dayOfWeek = 3), entry.course)
    }

    @Test fun movingChecksActualDestinationAndKeepsExistingClass() {
        val change = CourseChange(listOf(course), 13, course.copy(weeks = listOf(14), dayOfWeek = 2), CourseEditScope.CURRENT_WEEK)
        val saved = change.applyTo(listOf(course))
        assertEquals(2, saved.count { 14 in it.weeks })
        assertEquals(2, saved.occurrence("series", change.candidate.uniqueKey, 14)?.dayOfWeek)
        assertEquals(listOf(14), change.candidate.weeks)
    }
}
