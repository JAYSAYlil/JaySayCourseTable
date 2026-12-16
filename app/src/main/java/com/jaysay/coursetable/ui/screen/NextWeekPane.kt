package com.jaysay.coursetable.ui.screen

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jaysay.coursetable.R
import com.jaysay.coursetable.timeColumnWidth
import com.jaysay.coursetable.data.model.*
import com.jaysay.coursetable.data.repository.TableData
import com.jaysay.coursetable.ui.theme.buildResolvedCourseColorMap
import com.jaysay.coursetable.ui.theme.coursePalette
import com.jaysay.coursetable.util.TimeUtils
import com.jaysay.coursetable.util.rememberToday

internal fun resolveWeekGroups(
    days: List<Int>, coursesByDay: Map<Int, List<Course>>, week: Int, semesterStart: String,
    totalWeeks: Int, excluded: Set<Int>, exceptions: List<ScheduleDateException>, search: String = ""
): Map<Int, List<ResolvedDateCourse>> = days.mapNotNull { day ->
    val date = TimeUtils.semesterDateOrNull(semesterStart, week, day) ?: return@mapNotNull null
    val entries = ScheduleDateResolver.coursesOn(coursesByDay[day].orEmpty(), semesterStart,
        totalWeeks, excluded, exceptions, date)
    day to entries.filter { !it.isMakeup || CourseSearch.matches(it.course, search) }.map { entry ->
        if (entry.isMakeup) entry.copy(course = entry.course.copy(dayOfWeek = day)) else entry
    }
}.toMap()

@Composable
internal fun NextWeekPane(
    table: TableData, week: Int?, grid: Boolean, hideTimes: Boolean, scroll: ScrollState,
    hasCustomBackground: Boolean, onOpen: (Course, Int) -> Unit
) {
    if (week == null) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().testTag("preview-end"), Alignment.Center) {
            Text(stringResource(R.string.parallel_end), style = MaterialTheme.typography.titleLarge)
        }
        return
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val colors = remember(table.courses, dark) { buildResolvedCourseColorMap(table.courses, dark) }
    val workWeek = table.viewMode == ScheduleViewMode.WORK_WEEK
    val days = if (workWeek) (1..5).toList() else (1..7).toList()
    val excluded = remember(table.excludedWeeks) { table.excludedWeeks.toSet() }
    val status = remember(table, week) {
        AcademicCalendarStatusResolver.week(week, table.semesterStart, table.totalWeeks, excluded, table.dateExceptions, table.weekLabels)
    }
    val dates = remember(table, week) {
        days.mapNotNull { day -> TimeUtils.semesterDateOrNull(table.semesterStart, week, day)?.let { date ->
            day to AcademicCalendarStatusResolver.day(date, table.semesterStart, table.totalWeeks, excluded, table.dateExceptions, table.weekLabels)
        } }.toMap()
    }
    val groups = remember(table, week) {
        resolveWeekGroups(days, table.courses.groupBy(Course::dayOfWeek), week, table.semesterStart,
            table.totalWeeks, excluded, table.dateExceptions)
    }
    val courses = remember(groups) { groups.values.flatten() }
    Column(Modifier.fillMaxSize().safeDrawingPadding().testTag("preview-week-$week")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.parallel_week, week), style = MaterialTheme.typography.titleLarge)
            status.label?.let { Text(it, color = MaterialTheme.colorScheme.primary, maxLines = 2) }
            if (status.suspended) Text(stringResource(R.string.course_week_suspended, week))
            if (status.makeupCount > 0) Text(stringResource(R.string.course_calendar_detail_makeup, status.makeupCount))
        }
        if (grid) {
            val today = rememberToday().value
            val todayWeek = TimeUtils.semesterWeekOrNull(table.semesterStart, table.totalWeeks, today) ?: -1
            val gutter = timeColumnWidth(table.viewMode, hideTimes).dp
            DayHeader(days, gutter, week, table.semesterStart, todayWeek == week, today.dayOfWeek.value, dates, null)
            Column(Modifier.fillMaxSize().testTag("preview-scroll").verticalScroll(scroll)) {
                TableGrid(
                    courses, colors, days, gutter, if (workWeek) 116.dp else 106.dp, week,
                    onCourseClick = { onOpen(it, week) }, onEmptyCellClick = { _, _ -> },
                    periodTimes = table.periods, dark = dark, todayWeek = todayWeek, todayDow = today.dayOfWeek.value,
                    viewMode = table.viewMode, hasCustomBackground = hasCustomBackground, hideTimeSlots = hideTimes, preview = true
                )
            }
        } else {
            Column(Modifier.fillMaxSize().testTag("preview-list").verticalScroll(scroll).padding(horizontal = 16.dp)) {
                if (courses.isEmpty() && !status.suspended) Text(stringResource(R.string.parallel_empty))
                groups.forEach { (day, entries) ->
                    val date = dates[day] ?: return@forEach
                    if (entries.isNotEmpty() || date.hasDateAdjustment) {
                        Text("${date.date}  ${TimeUtils.getDayName(day)}", Modifier.padding(vertical = 10.dp),
                            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        if (date.dayOff) Text(date.dayOffTitle ?: stringResource(R.string.calendar_type_day_off))
                        if (date.cancelledCount > 0) Text(stringResource(R.string.course_calendar_detail_cancelled, date.cancelledCount))
                        if (date.makeupCount > 0) Text(stringResource(R.string.course_calendar_detail_makeup, date.makeupCount))
                    }
                    entries.forEach { entry ->
                        val course = entry.course
                        Row(Modifier.fillMaxWidth().testTag("preview-course-card-$day-${course.startPeriod}")
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.medium)
                            .clickable { onOpen(course, week) }.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Spacer(Modifier.width(5.dp).height(44.dp).background(colors[course.uniqueKey]
                                ?: colors[course.courseName] ?: coursePalette(dark).first(), MaterialTheme.shapes.small))
                            Column {
                                Text(course.courseName, style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.parallel_periods, course.startPeriod, course.endPeriod) + "  " + course.classroom,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
