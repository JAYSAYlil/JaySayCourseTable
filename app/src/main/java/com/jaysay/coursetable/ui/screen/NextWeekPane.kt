package com.jaysay.coursetable.ui.screen

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.model.*
import com.jaysay.coursetable.data.repository.TableData
import com.jaysay.coursetable.ui.theme.AppShapes
import com.jaysay.coursetable.ui.theme.buildResolvedCourseColorMap
import com.jaysay.coursetable.ui.theme.coursePalette
import com.jaysay.coursetable.util.TimeUtils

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

internal fun resolveWeekEntries(
    days: List<Int>,
    preparedSchedule: ScheduleDateResolver.Prepared,
    week: Int,
    semesterStart: String,
    search: String = ""
): List<ResolvedDateCourse> {
    val start = preparedSchedule.startDate ?: TimeUtils.semesterWeekStartOrNull(semesterStart) ?: return emptyList()
    val baseOffset = (week - 1L) * 7L
    val result = ArrayList<ResolvedDateCourse>()
    for (day in days) {
        val date = start.plusDays(baseOffset + day - 1L)
        val entries = preparedSchedule.coursesOn(date)
        for (entry in entries) {
            if (entry.isMakeup && search.isNotBlank() && !CourseSearch.matches(entry.course, search)) continue
            result.add(if (entry.isMakeup && entry.course.dayOfWeek != day) entry.copy(course = entry.course.copy(dayOfWeek = day)) else entry)
        }
    }
    return result
}

@Immutable
internal class WeekPreview(
    val week: Int,
    val days: List<Int>,
    courses: List<Course>,
    semesterStart: String,
    val totalWeeks: Int,
    excluded: Set<Int>,
    exceptions: List<ScheduleDateException>,
    labels: Map<Int, String>
) {
    val status = AcademicCalendarStatusResolver.week(week, semesterStart, totalWeeks, excluded, exceptions, labels)
    val dates = days.mapNotNull { day ->
        TimeUtils.semesterDateOrNull(semesterStart, week, day)?.let { date ->
            day to AcademicCalendarStatusResolver.day(date, semesterStart, totalWeeks, excluded, exceptions, labels)
        }
    }.toMap()
    val groups = resolveWeekGroups(days, courses.groupBy(Course::dayOfWeek), week, semesterStart,
        totalWeeks, excluded, exceptions)
    val entries = groups.values.flatten()
    val activeDayCount = groups.values.count { it.isNotEmpty() }
    val startRefDate = TimeUtils.refDate(week, days.first(), semesterStart)
    val endRefDate = TimeUtils.refDate(week, days.last(), semesterStart)
}

@Composable
internal fun NextWeekPane(table: TableData, week: Int?, scroll: ScrollState, onOpen: (Course, Int) -> Unit) {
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
    val preview = remember(table, week) {
        WeekPreview(week, days, table.courses, table.semesterStart, table.totalWeeks,
            table.excludedWeeks.toSet(), table.dateExceptions, table.weekLabels)
    }
    with(preview) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().testTag("preview-week-$week")) {
            NextWeekListHeader(
                week = week,
                totalWeeks = table.totalWeeks,
                courseCount = entries.size,
                activeDayCount = activeDayCount,
                startRefDate = startRefDate,
                endRefDate = endRefDate,
                status = status,
                dark = dark
            )
            Column(Modifier.fillMaxSize().testTag("preview-list").verticalScroll(scroll).padding(horizontal = 16.dp)) {
                if (entries.isEmpty() && !status.suspended) Text(stringResource(R.string.parallel_empty))
                groups.forEach { (day, entries) ->
                    val date = dates[day] ?: return@forEach
                    if (entries.isNotEmpty() || date.hasDateAdjustment) {
                        Text("${date.date}  ${TimeUtils.getDayName(day)}", Modifier.padding(vertical = 10.dp),
                            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        if (date.dayOff) Text(date.dayOffTitle ?: stringResource(R.string.calendar_type_day_off))
                        if (date.cancelledCount > 0) Text(stringResource(R.string.course_calendar_detail_cancelled, date.cancelledCount))
                        if (date.makeupCount > 0) Text(stringResource(R.string.course_calendar_detail_makeup, date.makeupCount))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        entries.forEach { entry ->
                            val course = entry.course
                            CourseListPanel(
                                color = colors[course.uniqueKey] ?: colors[course.courseName] ?: coursePalette(dark).first(),
                                modifier = Modifier.testTag("preview-course-card-$day-${course.startPeriod}")
                                    .clickable { onOpen(course, week) }
                            ) {
                                Text(course.courseName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    stringResource(R.string.parallel_periods, course.startPeriod, course.endPeriod) + "  " + course.classroom,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun WeekPreview.Overview(dark: Boolean) {
    val subtitleText = if (activeDayCount > 0) {
        stringResource(R.string.parallel_preview_subtitle, startRefDate, endRefDate, activeDayCount)
    } else {
        stringResource(R.string.parallel_preview_subtitle_empty, startRefDate, endRefDate)
    }
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("preview-week-$week")) {
        val narrowWindow = maxWidth < 360.dp
        val badgeWidth = maxWidth * 0.38f
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                    Text(
                        text = stringResource(R.string.parallel_preview_title),
                        style = if (narrowWindow) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 28.dp)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            val badgeText = status.label ?: stringResource(R.string.parallel_week_progress, week, totalWeeks.coerceAtLeast(1))
            val badgeIcon = when {
                status.suspended -> Icons.Rounded.EventBusy
                status.label != null -> Icons.AutoMirrored.Rounded.Label
                status.hasCalendarContext -> Icons.Rounded.EditCalendar
                else -> null
            }
            Surface(
                modifier = Modifier.widthIn(max = badgeWidth),
                shape = AppShapes.small,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (dark) 0.88f else 0.76f),
                border = BorderStroke(
                    0.75.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.56f else 0.30f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    badgeIcon?.let { icon ->
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun WeekPreview.Navigation(navigationHeight: Dp, dark: Boolean, todayWeek: Int, pressDirection: Float) {
    val highlighted = week == todayWeek
    val scheme = MaterialTheme.colorScheme
    val background = androidx.compose.animation.animateColorAsState(
        if (highlighted) scheme.primaryContainer.copy(alpha = if (dark) 0.92f else 0.88f)
        else scheme.surfaceVariant.copy(alpha = if (dark) 0.76f else 0.62f)
    )
    val outline = androidx.compose.animation.animateColorAsState(
        if (highlighted) scheme.primary.copy(alpha = if (dark) 0.62f else 0.36f)
        else scheme.outlineVariant.copy(alpha = 0.72f)
    )
    val courseCount = entries.size
    val capsuleSummary = when {
        status.suspended && status.label != null -> stringResource(R.string.course_week_label_suspended, status.label)
        status.suspended -> stringResource(R.string.course_calendar_context_suspended)
        status.label != null -> stringResource(R.string.course_week_label_count, status.label, courseCount)
        status.dateAdjustmentCount > 0 -> stringResource(
            R.string.course_week_adjustment_count, courseCount, status.dateAdjustmentCount
        )
        else -> stringResource(R.string.course_week_course_count, courseCount) +
            stringResource(R.string.parallel_week_next_suffix)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(navigationHeight)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = NavigationBottomPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.weight(1f).fillMaxHeight().testTag("preview-week-navigation")
                .capsuleMotion(week, highlighted, pressDirection),
            shape = CircleShape,
            color = background.value,
            border = BorderStroke(0.75.dp, outline.value)
        ) {
            PeriodTitle(Modifier.fillMaxSize().padding(horizontal = 12.dp), ScheduleViewMode.WEEK,
                week, stringResource(R.string.course_week_number, week), capsuleSummary,
                MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.primary)
        }
        Surface(
            modifier = Modifier.width(70.dp).fillMaxHeight().testTag("preview-dates"),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (dark) 0.70f else 0.54f),
            border = BorderStroke(
                0.75.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.68f)
            )
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = startRefDate,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = endRefDate,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun NextWeekListHeader(
    week: Int,
    totalWeeks: Int,
    courseCount: Int,
    activeDayCount: Int,
    startRefDate: String,
    endRefDate: String,
    status: AcademicCalendarWeekStatus,
    dark: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.parallel_week, week),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = AppShapes.small,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (dark) 0.85f else 0.72f)
            ) {
                Text(
                    text = stringResource(R.string.parallel_week_progress, week, totalWeeks.coerceAtLeast(1)),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Text(
            text = if (activeDayCount > 0) {
                stringResource(R.string.parallel_preview_subtitle, startRefDate, endRefDate, activeDayCount) +
                    " · " + stringResource(R.string.course_week_course_count, courseCount)
            } else {
                stringResource(R.string.parallel_preview_subtitle_empty, startRefDate, endRefDate)
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        status.label?.let { Text(it, color = MaterialTheme.colorScheme.primary, maxLines = 2) }
        if (status.suspended) Text(stringResource(R.string.course_week_suspended, week))
        if (status.makeupCount > 0) Text(stringResource(R.string.course_calendar_detail_makeup, status.makeupCount))
    }
}
