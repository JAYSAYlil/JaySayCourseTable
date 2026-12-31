package com.jaysay.coursetable.data.reminder

import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.preferences.PeriodTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReminderCalculatorTest {

    private val periods = listOf(
        PeriodTime("08:00", "08:45"),
        PeriodTime("08:55", "09:40"),
        PeriodTime("10:10", "10:55")
    )

    private fun course(
        name: String,
        weeks: List<Int>,
        dayOfWeek: Int,
        startPeriod: Int = 1,
        endPeriod: Int = 1,
        seriesId: String = "s-$name"
    ) = Course(
        courseId = "id-$name",
        courseName = name,
        classNumber = "",
        department = "",
        credits = 0f,
        weeks = weeks,
        dayOfWeek = dayOfWeek,
        startPeriod = startPeriod,
        endPeriod = endPeriod,
        teacher = "张老师",
        classroom = "教101",
        courseType = "",
        courseCategory = "",
        isOnline = false,
        assessmentMethod = "",
        seriesId = seriesId
    )

    @Test fun nextReminderUsesTriggerOrderAndDropsExpiredTriggers() {
        val prefs = com.jaysay.coursetable.data.preferences.AppPreferences(reminderEnabled = true)
        val date = LocalDate.of(2026, 2, 23)
        val first = CourseInstance(course("A", listOf(1), 1).copy(reminderMinutesOverride = 1), 1, date, 480, 525)
        val second = CourseInstance(course("B", listOf(1), 1).copy(reminderMinutesOverride = 60), 1, date, 535, 580)
        val both = listOf(first, second)
        assertEquals(second, ReminderCalculator.nextReminder(both, prefs, date.atTime(7, 54))?.first)
        assertEquals(first, ReminderCalculator.nextReminder(both, prefs, date.atTime(7, 55))?.first)
        assertEquals(null, ReminderCalculator.nextReminder(both, prefs, date.atTime(7, 59)))
    }

    @Test
    fun computesDateAndMinutesForWeek() {
        val instances = ReminderCalculator.courseInstances(
            courses = listOf(course("高数", weeks = listOf(1, 3), dayOfWeek = 1, startPeriod = 1, endPeriod = 1)),
            semesterStart = "2026-02-23", // 周一
            periods = periods,
            week = 1
        )
        assertEquals(1, instances.size)
        val instance = instances.single()
        assertEquals(LocalDate.of(2026, 2, 23), instance.date)
        assertEquals(8 * 60, instance.startMinute)
        assertEquals(8 * 60 + 45, instance.endMinute)
        assertEquals(1, instance.week)
    }

    @Test
    fun multiPeriodCourseUsesLastPeriodsEndTime() {
        val instance = ReminderCalculator.courseInstances(
            courses = listOf(course("高数", weeks = listOf(1), dayOfWeek = 1, startPeriod = 1, endPeriod = 2)),
            semesterStart = "2026-02-23",
            periods = periods,
            week = 1
        ).single()

        assertEquals(8 * 60, instance.startMinute)
        assertEquals(9 * 60 + 40, instance.endMinute)
    }

    @Test
    fun upcomingWindowDoesNotIncludeEighthDayAcrossWeekBoundary() {
        val instances = ReminderCalculator.upcomingInstances(
            courses = listOf(
                course("本周日", weeks = listOf(1), dayOfWeek = 7),
                course("下周日", weeks = listOf(2), dayOfWeek = 7)
            ),
            semesterStart = "2026-02-23",
            totalWeeks = 20,
            periods = periods,
            fromDate = LocalDate.of(2026, 3, 1),
            days = 7
        )

        assertEquals(listOf("本周日"), instances.map { it.course.courseName })
    }

    @Test
    fun eightDayRollingWindowIncludesNextWeeklyOccurrence() {
        val instances = ReminderCalculator.upcomingInstances(
            courses = listOf(course("每周一", weeks = listOf(1, 2), dayOfWeek = 1)),
            semesterStart = "2026-02-23",
            totalWeeks = 20,
            periods = periods,
            fromDate = LocalDate.of(2026, 2, 23),
            days = 8
        )

        assertEquals(listOf(1, 2), instances.map { it.week })
    }

    @Test
    fun filtersWeeksWithoutCourses() {
        val instances = ReminderCalculator.courseInstances(
            courses = listOf(course("高数", weeks = listOf(1), dayOfWeek = 1)),
            semesterStart = "2026-02-23",
            periods = periods,
            week = 2
        )
        assertTrue(instances.isEmpty())
    }

    @Test
    fun excludesExcludedWeeks() {
        val instances = ReminderCalculator.courseInstances(
            courses = listOf(course("高数", weeks = listOf(1, 3), dayOfWeek = 1)),
            semesterStart = "2026-02-23",
            periods = periods,
            week = 3,
            excludedWeeks = setOf(3)
        )
        assertTrue(instances.isEmpty())
    }

    @Test
    fun skipsCoursesWithInvalidPeriodTimes() {
        val bad = course("坏时间", weeks = listOf(1), dayOfWeek = 1)
        val instances = ReminderCalculator.courseInstances(
            courses = listOf(bad),
            semesterStart = "2026-02-23",
            periods = listOf(PeriodTime("not-a-time", "09:00")),
            week = 1
        )
        assertTrue(instances.isEmpty())
    }

    @Test
    fun reminderAtSubtractsAdvanceMinutes() {
        val instance = ReminderCalculator.courseInstances(
            courses = listOf(course("高数", weeks = listOf(1), dayOfWeek = 1, startPeriod = 1)),
            semesterStart = "2026-02-23",
            periods = periods,
            week = 1
        ).single()
        // 08:00 上课，提前 10 分钟 → 07:50
        assertEquals(
            LocalDate.of(2026, 2, 23).atTime(7, 50),
            ReminderCalculator.reminderAt(instance, 10)
        )
        // 提前 30 分钟 → 07:30
        assertEquals(
            LocalDate.of(2026, 2, 23).atTime(7, 30),
            ReminderCalculator.reminderAt(instance, 30)
        )
    }

    @Test fun makeupOutsideSemesterIsStillScheduled() {
        val date = LocalDate.parse("2027-02-01")
        val item = com.jaysay.coursetable.data.model.ScheduleDateException("late", date.toString(),
            com.jaysay.coursetable.data.model.ScheduleExceptionType.MAKEUP, makeupCourse = course("X", listOf(1), 1))
        val planned = ReminderCalculator.upcomingInstances(emptyList(), "2026-09-07", 20, periods, date, 7, exceptions = listOf(item))
        assertEquals(date, planned.single().date)
    }

    @Test fun longHolidayStillSchedulesFirstDayAndAllItsAlarms() {
        val today = LocalDate.parse("2026-09-07")
        val dates = listOf(20L, 20L, 21L).map(today::plusDays)
        assertEquals(dates.take(2), dates.asSequence().windowOrNextDay(today, 8) { it })
        assertEquals(listOf(today), (listOf(today) + dates).asSequence().windowOrNextDay(today, 8) { it })
    }
}
