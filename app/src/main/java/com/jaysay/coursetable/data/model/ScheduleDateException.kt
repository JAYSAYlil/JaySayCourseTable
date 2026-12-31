package com.jaysay.coursetable.data.model

import androidx.compose.runtime.Immutable
import com.jaysay.coursetable.util.TimeUtils
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

enum class ScheduleExceptionType { DAY_OFF, COURSE_CANCELLED, MAKEUP }

/** 具体日期的校历例外，可表示整日停课、单课停课或补课。 */
@Immutable
data class ScheduleDateException(
    val id: String = UUID.randomUUID().toString(),
    val date: String,
    val type: ScheduleExceptionType,
    val courseSeriesKey: String? = null,
    val makeupCourse: Course? = null,
    val title: String = ""
)

@Immutable
data class ResolvedDateCourse(val course: Course, val week: Int, val date: LocalDate, val isMakeup: Boolean, val exceptionId: String? = null)

object ScheduleDateResolver {
    /** Only semester days and explicitly scheduled makeups can contain courses. */
    fun candidateDates(start: LocalDate, totalWeeks: Int, exceptions: List<ScheduleDateException>): List<LocalDate> {
        val dates = sortedSetOf<LocalDate>()
        repeat(totalWeeks.coerceIn(0, 30) * 7) { dates += start.plusDays(it.toLong()) }
        exceptions.filter { it.type == ScheduleExceptionType.MAKEUP }.forEach { item ->
            runCatching { LocalDate.parse(item.date) }.getOrNull()?.let(dates::add)
        }
        return dates.toList()
    }

    /** Per-operation index: callers rebuild it when inputs change, never a global cache. */
    @Immutable
    class Prepared internal constructor(
        courses: List<Course>,
        private val semesterStart: String,
        private val totalWeeks: Int,
        excludedWeeks: Set<Int>,
        exceptions: List<ScheduleDateException>
    ) {
        internal val startDate: LocalDate? = TimeUtils.semesterWeekStartOrNull(semesterStart)
        private val coursesByDay = courses.groupBy(Course::dayOfWeek)
        internal val exceptionsByDate = exceptions.groupBy(ScheduleDateException::date)
        private val excludedWeeks = excludedWeeks.toSet()

        fun coursesOn(date: LocalDate): List<ResolvedDateCourse> {
            val start = startDate ?: return emptyList()
            val dayOffset = ChronoUnit.DAYS.between(start, date)
            val week = if (dayOffset < 0L) null else (dayOffset / 7L + 1L).toInt().takeIf { it in 1..totalWeeks }
            val dateKey = date.toString()
            val dayExceptions = exceptionsByDate[dateKey].orEmpty()
            if (week == null) {
                if (dayExceptions.isEmpty()) return emptyList()
                return makeupOnly(dayExceptions, date, dateKey)
            }
            val scheduleDay = (dayOffset % 7L + 1L).toInt()
            if (dayExceptions.isEmpty()) {
                if (week in excludedWeeks) return emptyList()
                val candidates = coursesByDay[scheduleDay] ?: return emptyList()
                var resolved: ArrayList<ResolvedDateCourse>? = null
                for (i in candidates.indices) {
                    val course = candidates[i]
                    if (week in course.weeks && course.dayOfWeek == scheduleDay) {
                        if (resolved == null) resolved = ArrayList(candidates.size)
                        resolved.add(ResolvedDateCourse(course, week, date, false))
                    }
                }
                if (resolved == null) return emptyList()
                if (resolved.size > 1) {
                    resolved.sortWith(periodOrder)
                }
                return resolved
            }
            return ScheduleDateResolver.coursesOn(
                coursesByDay[date.dayOfWeek.value].orEmpty(), semesterStart, totalWeeks,
                excludedWeeks, dayExceptions, date
            )
        }
    }

    private val periodOrder = compareBy<ResolvedDateCourse> { it.course.startPeriod }.thenBy { it.course.endPeriod }

    fun prepare(
        courses: List<Course>,
        semesterStart: String,
        totalWeeks: Int,
        excludedWeeks: Set<Int>,
        exceptions: List<ScheduleDateException>
    ): Prepared = Prepared(courses, semesterStart, totalWeeks, excludedWeeks, exceptions)

    fun coursesOn(
        courses: List<Course>,
        semesterStart: String,
        totalWeeks: Int,
        excludedWeeks: Set<Int>,
        exceptions: List<ScheduleDateException>,
        date: LocalDate
    ): List<ResolvedDateCourse> {
        val start = TimeUtils.semesterWeekStartOrNull(semesterStart) ?: return emptyList()
        val dayOffset = ChronoUnit.DAYS.between(start, date)
        val dateKey = date.toString()
        val week = TimeUtils.semesterWeekOrNull(semesterStart, totalWeeks, date)
            ?: return makeupOnly(exceptions, date, dateKey)
        val scheduleDay = (dayOffset % 7 + 1).toInt()
        var isDayOff = false
        val cancelledSeries = mutableSetOf<String>()
        val makeup = mutableListOf<ResolvedDateCourse>()
        exceptions.forEach { item ->
            if (item.date != dateKey) return@forEach
            when (item.type) {
                ScheduleExceptionType.DAY_OFF -> isDayOff = true
                ScheduleExceptionType.COURSE_CANCELLED -> item.courseSeriesKey?.let(cancelledSeries::add)
                ScheduleExceptionType.MAKEUP -> item.makeupCourse?.let {
                    makeup += ResolvedDateCourse(it, 0, date, true, item.id)
                }
            }
        }
        val regular = if (isDayOff || week in excludedWeeks) emptyList() else courses.asSequence()
            .filter { week in it.weeks && it.dayOfWeek == scheduleDay && it.seriesKey !in cancelledSeries }
            .map { ResolvedDateCourse(it, week, date, false) }
            .toList()
        val resolved = ArrayList<ResolvedDateCourse>(regular.size + makeup.size)
        resolved.addAll(regular)
        resolved.addAll(makeup)
        resolved.sortWith(compareBy<ResolvedDateCourse> { it.course.startPeriod }.thenBy { it.course.endPeriod })
        return resolved
    }

    fun normalize(
        exceptions: List<ScheduleDateException>,
        maxItems: Int = 500
    ): List<ScheduleDateException> = exceptions.asSequence().mapNotNull { item ->
        val date = runCatching { LocalDate.parse(item.date) }.getOrNull() ?: return@mapNotNull null
        when (item.type) {
            ScheduleExceptionType.DAY_OFF -> item.copy(
                date = date.toString(), courseSeriesKey = null, makeupCourse = null, title = item.title.trim().take(80)
            )
            ScheduleExceptionType.COURSE_CANCELLED -> item.courseSeriesKey?.takeIf(String::isNotBlank)?.let {
                item.copy(date = date.toString(), courseSeriesKey = it, makeupCourse = null, title = item.title.trim().take(80))
            }
            ScheduleExceptionType.MAKEUP -> item.makeupCourse?.let {
                item.copy(date = date.toString(), courseSeriesKey = it.seriesKey, makeupCourse = it, title = item.title.trim().take(80))
            }
        }
    }.distinctBy(ScheduleDateException::id).sortedBy(ScheduleDateException::date).take(maxItems).toList()

    private fun makeupOnly(
        exceptions: List<ScheduleDateException>,
        date: LocalDate,
        dateKey: String = date.toString()
    ): List<ResolvedDateCourse> =
        exceptions.asSequence()
            .filter { it.date == dateKey && it.type == ScheduleExceptionType.MAKEUP }
            .mapNotNull { item -> item.makeupCourse?.let { ResolvedDateCourse(it, 0, date, true, item.id) } }
            .toList()
}
