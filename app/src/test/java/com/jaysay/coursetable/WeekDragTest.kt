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

    private val card = Rect(0f, 0f, 50f, 120f)
    private val originalSlot = MoveSlot(3, 3, 4, card)

    @Test fun consecutiveResizesUseTheSavedOccurrence() {
        val drag = WeekDrag()
        var courses = listOf(course)
        for (end in 5..6) {
            drag.sync(false, 3, 5) { _, _, _ -> fail() }
            drag.resetInteraction()
            assertEquals(3, drag.week)
            assertFalse(drag.shouldSuppressClick())
            val saved = courses.single { drag.week in it.weeks }
            val resized = resizeCourse(saved, false, 112f, tops)!!
            courses = CourseChange(courses, drag.week, resized, CourseEditScope.CURRENT_WEEK).applyTo(courses)
            assertEquals(end, courses.single { 3 in it.weeks }.endPeriod)
            assertEquals(4, courses.single { 5 in it.weeks }.endPeriod)
        }
    }

    @Test fun armedRegionsKeepSingleAndDoublePeriodCentersDraggable() {
        for (height in listOf(106f, 212f)) {
            val bounds = Rect(0f, 40f, 50f, 40f + height)
            fun hit(y: Float, x: Float = 25f) =
                hitArmedRegion(Offset(x, y), bounds, bounds.top, bounds.bottom, 1f)
            assertEquals(ArmedRegion.TOP, hit(16f, -1f))
            assertEquals(ArmedRegion.OUTSIDE, hit(16f, -2f))
            assertEquals(ArmedRegion.TOP, hit(60f))
            assertEquals(ArmedRegion.BODY, hit(61f))
            assertEquals(ArmedRegion.BODY, hit(bounds.center.y))
            assertEquals(ArmedRegion.BODY, hit(bounds.bottom - 21))
            assertEquals(ArmedRegion.BOTTOM, hit(bounds.bottom - 20))
            assertEquals(ArmedRegion.BOTTOM, hit(bounds.bottom + 24))
            assertEquals(ArmedRegion.OUTSIDE, hit(bounds.bottom + 25))
        }
    }

    @Test fun previewMoveBackPreservesLeftOccurrenceAndUndoes() {
        val both = course.copy(weeks = listOf(12, 13))
        val before = listOf(both)
        val moved = originalSlot.copy(day = 4).move(both, true)!!.copy(weeks = listOf(12))
        val after = CourseChange(before, 13, moved, CourseEditScope.CURRENT_WEEK).applyTo(before)
        assertEquals(listOf(both.copy(weeks = listOf(12)), moved), after)
        assertEquals(before, CourseSeriesUndo.capture(before, after, both.seriesKey).restore(after))
    }

    @Test fun previewResizeChangesOnlyWeekThirteen() {
        val both = course.copy(weeks = listOf(12, 13))
        val before = listOf(both)
        val resized = resizeCourse(both, false, tops[4] - tops[3], tops)!!
        val after = CourseChange(before, 13, resized, CourseEditScope.CURRENT_WEEK).applyTo(before)
        assertEquals(both.copy(weeks = listOf(12)), after.single { 12 in it.weeks })
        assertEquals(both.copy(weeks = listOf(13), endPeriod = 5), after.single { 13 in it.weeks })
    }

    @Test fun resolvesBothPanesAndRejectsDividerAndOutside() {
        val columns = listOf(DayColumn(3, 40f, 90f))
        val grids = listOf(DropGrid(12, Rect(0f, 0f, 100f, 600f), columns),
            DropGrid(13, Rect(101f, -106f, 201f, 494f), columns))
        fun at(x: Float) = resolveDrop(Offset(x, 30f), grids, tops, 106f, 2)
        assertEquals(12, at(50f)?.first)
        assertEquals(13, at(151f)?.first)
        assertEquals(2, at(151f)?.second?.start)
        assertNull(at(100.5f))
        assertNull(at(205f))
        assertNull(at(-1f))
    }

    @Test fun edgeGripsFallBackToFingerOnlyInsideVisibleDayColumns() {
        val columns = (1..7).map { DayColumn(it, 46f + (it - 1) * 50, 46f + it * 50) }
        val grid = DropGrid(3, Rect(0f, 0f, 400f, 600f), columns)
        fun at(x: Float, grip: Float) = resolveDrop(Offset(x, 100f), listOf(grid), tops, 106f, 2,
            Offset(grip, 30f), 50f)?.second
        assertEquals(7, at(393f, 2f)?.day)
        assertEquals(1, at(49f, 48f)?.day)
        assertNull(at(20f, 10f))
        assertNull(at(405f, 2f))
        assertNull(at(-5f, 48f))
    }

    @Test fun edgeStopsOnExitAndAtSemesterLimits() {
        fun edge(x: Int, week: Int) = edgeDirection(Offset(x.toFloat(), 30f), Rect(0f, 0f, 400f, 500f), 12f, week, 20)
        assertEquals(-1, edge(1, 12))
        assertEquals(1, edge(399, 12))
        assertEquals(0, edge(1, 1))
        assertEquals(0, edge(399, 20))
        assertEquals(0, edge(375, 12))
        assertEquals(0, edge(200, 12))
        assertEquals(0, edge(400, 12))
    }

    @Test fun crossWeekKeepsDestinationAndMetadataAndChecksBothConflicts() {
        val other = course.copy(seriesId = "other", courseName = "Other", weeks = listOf(5))
        val before = listOf(course.copy(weeks = listOf(3, 5)), other)
        val moved = slot(150, 232)!!.move(course, true)!!.copy(weeks = listOf(5))
        val change = CourseChange(before, 3, moved, CourseEditScope.CURRENT_WEEK)
        val conflicts = CourseImportAnalyzer.findConflicts(change.comparison, change.candidate, includeIdentical = true)
        assertEquals(2, conflicts.size)
        assertTrue(conflicts.all { it.overlappingWeeks == listOf(5) })
        val after = change.applyTo(before)
        assertEquals(listOf(course.copy(weeks = listOf(5)), moved, other), after)
        assertEquals(before, CourseSeriesUndo.capture(before, after, course.seriesKey).restore(after))
    }

    @Test fun lowerGripSnapsAcrossHeadersAndClampsToLastPair() {
        val grid = DropGrid(3, Rect(0f, 0f, 150f, 1120f),
            listOf(DayColumn(1, 40f, 90f), DayColumn(2, 91f, 141f)))
        fun at(x: Float, y: Float) = resolveDrop(Offset(x, y), listOf(grid), tops, 106f, 2,
            Offset(10f, 175f), 50f)?.second
        assertEquals(3, at(50f, 407f)?.start)
        assertEquals(9, at(50f, 1110f)?.start)
        assertEquals(2, at(75.9f, 407f)?.day)
        assertNull(at(24f, 407f))
        assertEquals(2, at(127f, 407f)?.day)
        assertNull(at(50f, 1200f))
        for (i in listOf(4, 8)) for (gap in 1..20) {
            assertEquals(i + 1, at(50f, tops[i] - gap + 175)?.start)
        }
        assertEquals(3, slot(60, 285)?.start)
    }

    @Test fun resizeSnapsBothEdgesAndPreservesUndoAndConflictScope() {
        fun resize(top: Boolean, delta: Int) = resizeCourse(course, top, delta.toFloat(), tops)
        assertNull(resize(true, 0))
        assertNull(resize(false, 20))
        assertEquals(1, resize(true, -9999)?.startPeriod)
        assertEquals(4, resize(true, 9999)?.startPeriod)
        assertEquals(3, resize(false, -9999)?.endPeriod)
        assertEquals(10, resize(false, 9999)?.endPeriod)
        assertEquals(2, resize(true, -106)?.startPeriod)
        val changed = resize(false, 112)!!
        assertEquals(5, changed.endPeriod)
        val other = course.copy(seriesId = "lab", courseName = "Lab", startPeriod = 5, endPeriod = 5)
        val before = listOf(course, other)
        val change = CourseChange(before, 3, changed, CourseEditScope.CURRENT_WEEK)
        assertEquals(listOf(3), CourseImportAnalyzer.findConflicts(change.comparison, change.candidate)
            .single().overlappingWeeks.toList())
        val after = change.applyTo(before)
        assertEquals(before, CourseSeriesUndo.capture(before, after, course.seriesKey).restore(after))
    }

    @Test fun mapsMeasuredColumnsHeadersAndScrolledRows() {
        assertEquals(1, slot(46, 20)?.day)
        assertEquals(5, slot(295, 20, days = 5)?.day)
        assertEquals(5, slot(296, 20, days = 5)?.day)
        assertEquals(7, slot(395, 20)?.day)
        assertEquals(7, slot(396, 20)?.day)
        assertNull(slot(45, 20))
        assertEquals(1, slot(60, 19)?.start)
        assertEquals(5, slot(60, 444)?.start)
        assertEquals(9, slot(60, 507, 400)?.start)
        assertEquals(MoveSlot(4, 5, 6, Rect(196f, 464f, 246f, 676f)), slot(210, 64, 400))
        assertEquals(9, slot(210, 508, 400)?.start)
        assertEquals(570f, slot(210, 338)?.bounds?.bottom)
    }

    @Test fun rejectsOriginalOffscreenAndBlockedRecords() {
        assertNull(slot(150, 232)!!.move(course))
        assertNull(slot(150, -30, 400))
        assertNull(slot(150, 630, 100))
        assertEquals(9, slot(150, 514, 500)?.start)
        assertEquals(10, slot(150, 514, 500, span = 1)?.end)
        assertEquals(10, slot(150, 520, 600, span = 1)?.start)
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
