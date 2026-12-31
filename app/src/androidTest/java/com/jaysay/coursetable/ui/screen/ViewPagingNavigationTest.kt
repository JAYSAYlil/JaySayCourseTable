package com.jaysay.coursetable.ui.screen

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.data.preferences.ThemeMode
import com.jaysay.coursetable.ui.theme.JaySayTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 视图分页导航回归：
 * - 周视图手指未松开时胶囊跟随跨页，停稳后只回写一次；
 * - 日视图存在按天翻页区域，滑动后向视图回写周次与聚焦日；
 * - 月视图存在按月翻页区域（月内课程与点击跳转由 MonthGridNavigationTest 覆盖）。
 */
@RunWith(AndroidJUnit4::class)
class ViewPagingNavigationTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleCourse(name: String, day: Int) = Course(
        courseId = "paging-$name", courseName = name, classNumber = "T-01",
        department = "示例学院", credits = 2f, weeks = (1..20).toList(),
        dayOfWeek = day, startPeriod = 1, endPeriod = 2,
        teacher = "教师", classroom = "教室", courseType = "必修",
        courseCategory = "专业课", isOnline = false, assessmentMethod = "考试",
        seriesId = "paging-series-$name"
    )

    @Test
    fun suspendedWeekKeepsItsLastLabelUntilStripFinishesShrinking() {
        val suspended = mutableStateOf(true)
        val courses = listOf(sampleCourse("高等数学", 1))
        val strip = hasTestTag("calendar-context-strip")
        val label = "校庆停课"
        composeRule.setContent {
            JaySayTheme(themeMode = ThemeMode.LIGHT) {
                CourseTableScreen(
                    courses = courses, currentWeek = 1, onImportClick = {}, onCourseClick = {},
                    onWeekChange = {}, semesterStart = "2030-02-04",
                    excludedWeeks = if (suspended.value) listOf(1) else emptyList(),
                    weekLabels = if (suspended.value) mapOf(1 to label) else emptyMap(),
                    viewMode = ScheduleViewMode.WEEK, onViewModeChange = {},
                    focusedDay = 1, onFocusedDayChange = {}
                )
            }
        }
        val text = composeRule.onNode(hasText(label) and hasAnyAncestor(strip), useUnmergedTree = true)
        text.assertExists()
        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.runOnIdle { suspended.value = false }
            composeRule.mainClock.advanceTimeBy(48)
            text.assertExists()
            composeRule.mainClock.advanceTimeBy(1000)
            composeRule.onNode(strip).assertDoesNotExist()
            composeRule.runOnIdle { suspended.value = true }
            composeRule.mainClock.advanceTimeBy(48)
            text.assertExists()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun weekCapsuleFollowsFingerBeforeReportingSettledWeek() {
        val reports = mutableListOf<Int>()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun assertWeek(week: Int) {
            val title = context.getString(R.string.course_week_number, week)
            composeRule.onNode(
                hasText(title) and hasAnyAncestor(hasTestTag("week-navigation")),
                useUnmergedTree = true
            ).assertExists()
        }
        composeRule.setContent {
            JaySayTheme(themeMode = ThemeMode.LIGHT) {
                CourseTableScreen(
                    courses = listOf(sampleCourse("高等数学", 1)),
                    currentWeek = 1, // 暂不回传落定值，验证等待模型期间不会闪回。
                    onImportClick = {},
                    onCourseClick = {},
                    onWeekChange = { reports.add(it) },
                    semesterStart = "2030-02-04",
                    totalWeeks = 20,
                    viewMode = ScheduleViewMode.WEEK,
                    onViewModeChange = {},
                    focusedDay = 1,
                    onFocusedDayChange = {}
                )
            }
        }
        val pager = composeRule.onNodeWithTag("week-swipe-area")
        assertWeek(1)
        pager.performTouchInput {
            down(Offset(width * .9f, center.y))
            moveTo(Offset(width * .75f, center.y))
            moveTo(Offset(width * .1f, center.y))
        }
        assertWeek(2)
        composeRule.runOnIdle { assertTrue(reports.isEmpty()) }
        pager.performTouchInput { moveTo(Offset(width * .85f, center.y)) }
        assertWeek(1)
        composeRule.runOnIdle { assertTrue(reports.isEmpty()) }
        pager.performTouchInput {
            moveTo(Offset(width * .1f, center.y))
            advanceEventTime(200)
            up()
        }
        composeRule.runOnIdle { assertEquals(listOf(2), reports) }
        assertWeek(2)
    }

    @Test
    fun dayViewSwipeRewritesWeekAndDay() {
        val weeks = mutableListOf<Int>()
        val days = mutableListOf<Int>()
        composeRule.setContent {
            JaySayTheme(themeMode = ThemeMode.LIGHT) {
                CourseTableScreen(
                    courses = listOf(sampleCourse("高等数学", 1), sampleCourse("体育", 3)),
                    currentWeek = 1,
                    onImportClick = {},
                    onCourseClick = {},
                    onWeekChange = { weeks.add(it) },
                    semesterStart = "2030-02-04",
                    totalWeeks = 20,
                    viewMode = ScheduleViewMode.DAY,
                    onViewModeChange = {},
                    focusedDay = 1,
                    onFocusedDayChange = { days.add(it) }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("day-swipe-area").assertExists()

        // 向左滑一天：聚焦日推进；连续滑到周日后再滑应跨入下一周。
        repeat(7) {
            composeRule.onNodeWithTag("day-swipe-area").performTouchInput { swipeLeft() }
            composeRule.waitForIdle()
        }
        assertTrue("滑动应回写聚焦日", days.isNotEmpty())
        assertTrue("聚焦日应在 1..7 范围内", days.last() in 1..7)
        assertTrue("滑动应回写周次", weeks.isNotEmpty())
    }

    @Test
    fun monthViewPagingAreaExists() {
        composeRule.setContent {
            JaySayTheme(themeMode = ThemeMode.LIGHT) {
                CourseTableScreen(
                    courses = listOf(sampleCourse("高等数学", 2)),
                    currentWeek = 1,
                    onImportClick = {},
                    onCourseClick = {},
                    onWeekChange = {},
                    semesterStart = "2030-02-04",
                    totalWeeks = 20,
                    viewMode = ScheduleViewMode.MONTH,
                    onViewModeChange = {},
                    focusedDay = 1,
                    onFocusedDayChange = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("month-swipe-area").assertExists()
    }
}
