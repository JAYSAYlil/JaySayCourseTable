package com.jaysay.coursetable

import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.model.CourseSeriesOperations
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.ui.screen.CourseEditScope

internal enum class PaneMode { SINGLE, LIST, GRIDS }

internal data class ScheduleLayout(val mode: PaneMode, val leftWidth: Float)

internal fun timeColumnWidth(mode: ScheduleViewMode, hideTimes: Boolean): Int = when {
    mode == ScheduleViewMode.DAY -> if (hideTimes) 30 else 64
    hideTimes -> 26
    mode == ScheduleViewMode.WORK_WEEK -> 50
    else -> 46
}

internal fun scheduleLayout(width: Float, fontScale: Float, hideTimes: Boolean, view: ScheduleViewMode): ScheduleLayout {
    val scale = fontScale.coerceAtLeast(1f)
    val workWeek = view == ScheduleViewMode.WORK_WEEK
    val gutter = timeColumnWidth(view, hideTimes)
    val grid = gutter + (if (workWeek) 5 * 58f else 7 * 48f) * scale + 16f
    val remaining = width - 1f
    return when {
        view != ScheduleViewMode.WEEK && !workWeek -> ScheduleLayout(PaneMode.SINGLE, width)
        remaining >= 2 * grid -> ScheduleLayout(PaneMode.GRIDS, remaining / 2)
        remaining >= grid + 280f * scale -> ScheduleLayout(PaneMode.LIST, maxOf(grid, remaining / 2))
        else -> ScheduleLayout(PaneMode.SINGLE, width)
    }
}

internal fun previewWeek(week: Int, totalWeeks: Int): Int? = if (week in 1 until totalWeeks) week + 1 else null

internal fun List<Course>.occurrence(series: String, key: String?, week: Int): Course? {
    val records = filter { it.seriesKey == series && week in it.weeks }
    return records.firstOrNull { it.uniqueKey == key } ?: records.firstOrNull()
}

internal fun Course.forSeriesEdit(courses: List<Course>): Course = copy(
    weeks = courses.filter { it.seriesKey == seriesKey }.flatMap(Course::weeks).distinct().sorted(),
    seriesId = seriesKey
)

internal class CourseChange(
    courses: List<Course>, val week: Int, edited: Course, private val scope: CourseEditScope
) {
    private val series = edited.seriesKey
    private val existing = courses.filter { it.seriesKey == series }.flatMap(Course::weeks).toSet()
    private val selected = edited.weeks.toSet()
    val candidate = edited.copy(weeks = when (scope) {
        CourseEditScope.ALL_WEEKS -> edited.weeks
        CourseEditScope.FROM_CURRENT_WEEK -> edited.weeks.filter { it >= week }
        CourseEditScope.CURRENT_WEEK -> if (selected == existing) listOf(week) else edited.weeks
    })
    val comparison = courses.mapNotNull { record ->
        when {
            record.seriesKey != series -> record
            scope == CourseEditScope.ALL_WEEKS -> null
            scope == CourseEditScope.FROM_CURRENT_WEEK -> record.withoutWeeks(record.weeks.filter { it >= week }.toSet())
            else -> record.withoutWeeks(setOf(week))
        }
    }

    fun applyTo(courses: List<Course>): List<Course> = when (scope) {
        CourseEditScope.ALL_WEEKS -> CourseSeriesOperations.replaceAll(courses, series, candidate)
        CourseEditScope.FROM_CURRENT_WEEK -> CourseSeriesOperations.replaceFromWeekOnward(courses, series, week, candidate, selected)
        CourseEditScope.CURRENT_WEEK -> CourseSeriesOperations.replaceCurrentWeekInstance(courses, series, week, candidate, selected, existing)
    }
}
