package com.jaysay.coursetable

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.jaysay.coursetable.data.model.*
import com.jaysay.coursetable.data.repository.TableData
import com.jaysay.coursetable.ui.screen.CourseTableScreen
import com.jaysay.coursetable.util.TimeUtils
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

class ParallelScheduleUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val width = mutableIntStateOf(1280)
    private val tall = mutableStateOf(false)
    private val fontScale = mutableStateOf(1f)
    private lateinit var model: MainViewModel
    private lateinit var original: TableData
    private val course = Course("parallel", "Calculus", "", "", 0f, (1..20).toList(), 1, 9, 10,
        "", "A101", "", "", false, "", seriesId = "parallel")

    private fun install(table: TableData) {
        val ready = AtomicBoolean()
        rule.runOnIdle {
            model.setScheduleViewMode(table.viewMode)
            model.updateActiveTable(table, onError = { throw it })
            model.updateCourses({ table.courses }, onComplete = { ready.set(true) }, onError = { throw it })
        }
        rule.waitUntil(20_000) { ready.get() }
    }

    @Before fun setUp() {
        val activity = rule.activity
        rule.runOnIdle { model = ViewModelProvider(activity)[MainViewModel::class.java] }
        rule.waitUntil(20_000) { !model.state.isLoading }
        original = model.state.activeTable
        install(TableData("Parallel", listOf(course, course.copy(courseId = "other", seriesId = "other",
            courseName = "Physics", dayOfWeek = 2))))
        rule.runOnIdle {
            model.setWeek(12)
            activity.setContent {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val height = if (tall.value) 1200 else if (width.intValue == 1280) 700 else 800
                    val scale = minOf(constraints.maxWidth / 1280f, constraints.maxHeight / maxOf(800, height).toFloat())
                    CompositionLocalProvider(LocalDensity provides Density(scale, fontScale.value)) {
                        Box(Modifier.size(width.intValue.dp, height.dp)) {
                            activity.AppContent()
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @After fun restore() {
        if (::original.isInitialized) install(original)
    }

    private fun tag(name: String) = rule.onNodeWithTag(name)
    private fun leftCard(day: Int) = rule.onNode(hasTestTag("course-card-$day-9") and hasAnyAncestor(hasTestTag("schedule-scroll")))
    private fun resize(dp: Int) {
        rule.runOnIdle { width.intValue = dp }
        rule.waitForIdle()
    }
    private fun back() {
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }
    private fun scroll(name: String) = tag(name).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private val moving = course.copy(dayOfWeek = 3, startPeriod = 1, endPeriod = 2)
    private val blocker = moving.copy(courseId = "lab", seriesId = "lab", courseName = "Lab",
        dayOfWeek = 4, startPeriod = 3, endPeriod = 3)

    private fun prepareDrag(records: List<Course>, exceptions: List<ScheduleDateException> = emptyList(),
                            mode: ScheduleViewMode = ScheduleViewMode.WEEK) {
        rule.runOnIdle { tall.value = true }
        install(TableData("Drag", records, dateExceptions = exceptions, viewMode = mode))
        rule.waitForIdle()
    }

    private fun source() = rule.onNode(hasTestTag("course-card-3-1") and hasAnyAncestor(hasTestTag("schedule-scroll")))
    private fun startDrag(conflict: Boolean = false) {
        val matcher = if (conflict) hasTestTag("course-card-4-3") else
            hasContentDescription(rule.activity.getString(R.string.course_empty_cell_desc, TimeUtils.getDayName(4), 3))
        val target = rule.onNode(matcher and hasAnyAncestor(hasTestTag("schedule-scroll")))
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center
        val card = source().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        source().performTouchInput {
            down(Offset(center.x, height * 0.25f))
            advanceEventTime(800)
            moveTo(target - card.topLeft)
        }
        tag("move-slot-4-3-4").assertIsDisplayed()
        tag("move-preview").assertIsDisplayed()
    }

    @Test fun dragShowsTwoPeriodsAndOnlyMovesConfirmedWeek() {
        prepareDrag(listOf(moving))
        startDrag()
        assertEquals(listOf(moving), model.state.courses)
        source().performTouchInput { up() }
        rule.onNodeWithText(rule.activity.getString(R.string.course_move_current, 12)).assertIsSelected()
        assertEquals(listOf(moving), model.state.courses)
        rule.onNodeWithText(rule.activity.getString(R.string.edit_save)).performClick()
        rule.waitUntil(10_000) { model.state.courses.size == 2 }
        assertEquals(moving.copy(weeks = listOf(12), dayOfWeek = 4, startPeriod = 3, endPeriod = 4),
            model.state.courses.single { 12 in it.weeks })
        assertEquals(moving.weeks - 12, model.state.courses.single { 12 !in it.weeks }.weeks)
        tag("page-COURSE_DETAIL").assertDoesNotExist()
        rule.onNodeWithText(rule.activity.getString(R.string.main_snackbar_action_undo)).performClick()
        rule.waitUntil(10_000) { model.state.courses == listOf(moving) }
    }

    @Test fun workWeekSameCellOutsideAndCancelNeverSaveOrClick() {
        val records = listOf(moving.copy(weeks = listOf(12)))
        prepareDrag(records, mode = ScheduleViewMode.WORK_WEEK)
        source().performTouchInput { longClick() }
        tag("page-COURSE_DETAIL").assertDoesNotExist()
        startDrag()
        source().performTouchInput { moveTo(Offset(-1000f, center.y)); up() }
        tag("move-preview").assertDoesNotExist()
        startDrag()
        source().performTouchInput { cancel() }
        tag("move-preview").assertDoesNotExist()
        assertEquals(records, model.state.courses)
        assertEquals(12, model.state.currentWeek)
        source().performTouchInput { click() }
        tag("page-COURSE_DETAIL").assertIsDisplayed()
    }

    @Test fun scopeCancelAndResizeInvalidateTheMove() {
        prepareDrag(listOf(moving))
        startDrag()
        source().performTouchInput { up() }
        rule.onNodeWithText(rule.activity.getString(R.string.dialog_button_cancel)).performClick()
        assertEquals(listOf(moving), model.state.courses)
        startDrag()
        resize(720)
        tag("move-preview").assertDoesNotExist()
        tag("week-swipe-area").performTouchInput { up() }
        rule.onNodeWithText(rule.activity.getString(R.string.course_move_current, 12)).assertDoesNotExist()
        assertEquals(listOf(moving), model.state.courses)
    }

    @Test fun conflictRequiresExplicitSecondConfirmation() {
        val records = listOf(moving.copy(weeks = listOf(12)), blocker)
        prepareDrag(records)
        startDrag(true)
        source().performTouchInput { up() }
        rule.onNodeWithText(rule.activity.getString(R.string.dialog_button_back_to_edit)).performClick()
        assertEquals(records, model.state.courses)
        startDrag(true)
        source().performTouchInput { up() }
        rule.onNodeWithText(rule.activity.getString(R.string.dialog_title_course_conflict)).assertExists()
        assertEquals(records, model.state.courses)
        rule.onNodeWithText(rule.activity.getString(R.string.dialog_button_save_anyway)).performClick()
        rule.waitUntil(10_000) { model.state.courses.all { it.dayOfWeek == 4 } }
        assertTrue(blocker in model.state.courses)
    }

    @Test fun makeupIsNotDraggableEvenWhenSeriesMatches() {
        val date = TimeUtils.semesterDateOrNull(TimeUtils.currentWeekStartDate(), 12, 3)!!
        prepareDrag(listOf(course), listOf(ScheduleDateException(date = date.toString(),
            type = ScheduleExceptionType.MAKEUP, makeupCourse = moving)))
        source().performTouchInput { longClick() }
        rule.onNodeWithText(rule.activity.getString(R.string.course_move_makeup)).assertIsDisplayed()
        tag("move-preview").assertDoesNotExist()
        tag("page-COURSE_DETAIL").assertDoesNotExist()
        assertEquals(listOf(course), model.state.courses)
    }

    @Test fun readOnlyLongPressShowsReasonWithoutAction() {
        val activity = rule.activity
        rule.runOnIdle {
            activity.setContent {
                CourseTableScreen(listOf(moving), 12, {}, { error("click") }, {},
                    viewMode = ScheduleViewMode.WEEK, onViewModeChange = {}, focusedDay = 3,
                    onFocusedDayChange = {}, readOnlyMessage = "Read only", onCourseMove = { error("move") })
            }
        }
        source().performTouchInput { longClick() }
        rule.onNodeWithText(activity.getString(R.string.course_move_read_only)).assertIsDisplayed()
        tag("move-preview").assertDoesNotExist()
    }

    @Test fun shortSwipesStillPageAndScrollAndPreviewCannotMove() {
        prepareDrag(listOf(moving))
        tag("preview-course-card-3-1").performTouchInput { longClick() }
        tag("move-preview").assertDoesNotExist()
        if (rule.onAllNodesWithTag("page-COURSE_DETAIL").fetchSemanticsNodes().isNotEmpty()) back()
        tag("week-swipe-area").performTouchInput { swipeLeft() }
        rule.waitUntil(10_000) { model.state.currentWeek == 13 }
        tag("week-swipe-area").performTouchInput { swipeRight() }
        rule.waitUntil(10_000) { model.state.currentWeek == 12 }
        tag("schedule-scroll").performTouchInput { swipeUp() }
        assertTrue(scroll("schedule-scroll") > 0f)
        assertEquals(listOf(moving), model.state.courses)
    }

    private fun assertAligned() {
        fun bounds(name: String) = tag(name).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        fun sameRow(left: String, right: String) {
            val first = bounds(left)
            val second = bounds(right)
            assertEquals("$left / $right top", first.top, second.top, 0f)
            assertEquals("$left / $right bottom", first.bottom, second.bottom, 0f)
        }
        sameRow("week-navigation", "preview-week-navigation")
        sameRow("week-navigation", "preview-dates")
        sameRow("week-ruler", "preview-ruler")
        sameRow("day-header", "preview-day-header")
        assertEquals(bounds("schedule-scroll").top, bounds("preview-scroll").top, 0f)
    }

    @Test fun pairedRowsStayAlignedAcrossResizeSearchAndCalendar() {
        assertAligned()
        val overview = tag("preview-week-13").fetchSemanticsNode()
        val padding = with(overview.layoutInfo.density) { 8.dp.roundToPx() }
        assertEquals(overview.boundsInRoot.bottom + padding,
            tag("week-navigation").fetchSemanticsNode().boundsInRoot.top, 0f)
        assertEquals(tag("week-ruler").fetchSemanticsNode().boundsInRoot.bottom,
            tag("day-header").fetchSemanticsNode().boundsInRoot.top, 0f)
        rule.runOnIdle { tall.value = true }
        resize(860)
        assertAligned()
        resize(1280)
        rule.runOnIdle { fontScale.value = 1.5f }
        assertAligned()
        val table = model.state.activeTable
        install(table.copy(weekLabels = mapOf(12 to "Review")))
        assertAligned()
        install(table.copy(weekLabels = mapOf(13 to "Next week with a very long calendar label")))
        assertAligned()
        tag("course-search-button").performClick()
        tag("course-search-input").assertIsDisplayed()
        assertAligned()
    }

    @Test fun gridListAndSingleFollowWeekAndCalendar() {
        assertAligned()
        tag("week-swipe-area").performTouchInput { swipeLeft() }
        tag("preview-week-14").assertIsDisplayed()
        rule.runOnIdle { model.setWeek(12) }
        val table = model.state.activeTable
        val date = TimeUtils.semesterDateOrNull(table.semesterStart, 13, 3)!!
        install(table.copy(excludedWeeks = listOf(13), weekLabels = mapOf(13 to "Break"),
            dateExceptions = listOf(ScheduleDateException(date = date.toString(), type = ScheduleExceptionType.MAKEUP,
                makeupCourse = course.copy(courseName = "Makeup")))))
        tag("preview-course-card-1-9").assertDoesNotExist()
        tag("preview-course-card-3-9").assertExists()
        assertAligned()
        resize(720)
        tag("preview-list").assertIsDisplayed()
        rule.onNodeWithText("Break").assertExists()
        rule.onNodeWithText(date.toString(), substring = true).assertExists()
        tag("preview-course-card-3-9").performClick()
        tag("page-COURSE_DETAIL").assertIsDisplayed()
        back()
        resize(390)
        tag("preview-list").assertDoesNotExist()
        tag("schedule-scroll").assertIsDisplayed()
        resize(1280)
        rule.runOnIdle { model.setWeek(20) }
        rule.onNodeWithText(rule.activity.getString(R.string.parallel_end)).assertIsDisplayed()
    }

    @Test fun nextWeekEditKeepsBothScrollPositionsAndOnlySplitsThirteen() {
        leftCard(1).performScrollTo()
        val left = scroll("schedule-scroll")
        tag("preview-course-card-1-9").performScrollTo()
        val right = scroll("preview-scroll")
        assertTrue(left > 0 && right > 0)
        tag("preview-course-card-1-9").performClick()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.detail_edit)).performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.edit_weeks_editing_week, 13)).assertExists()
        tag("course-name-input").performTextReplacement("Changed")
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.edit_close)).performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.edit_continue)).performClick()
        tag("course-save-button").performClick()
        rule.waitUntil(20_000) { model.state.courses.any { it.courseName == "Changed" } }
        val records = model.state.courses.filter { it.seriesKey == course.seriesKey }
        assertEquals(listOf(13), records.single { it.courseName == "Changed" }.weeks)
        assertEquals(course.weeks - 13, records.single { it.courseName == "Calculus" }.weeks)
        rule.onNode(hasText("Changed") and hasAnyAncestor(hasTestTag("page-COURSE_DETAIL"))).assertExists()
        back()
        assertEquals(12, model.state.currentWeek)
        assertEquals(left, scroll("schedule-scroll"), 1f)
        assertEquals(right, scroll("preview-scroll"), 1f)
    }

    @Test fun movingFromPreviewChecksConflictAtDestinationAndKeepsOriginal() {
        tag("preview-course-card-1-9").performScrollTo().performClick()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.detail_edit)).performClick()
        tag("course-name-input").performTextReplacement("Moved")
        tag("course-weeks-clear").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        tag("course-week-14").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        tag("course-save-button").performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.dialog_button_save_anyway)).performClick()
        rule.waitUntil(20_000) { model.state.courses.any { it.courseName == "Moved" } }
        val records = model.state.courses.filter { it.seriesKey == course.seriesKey }
        assertEquals(2, records.count { 14 in it.weeks })
        assertEquals(course.weeks - 13, records.single { it.courseName == "Calculus" }.weeks)
        rule.onNode(hasText("Moved") and hasAnyAncestor(hasTestTag("page-COURSE_DETAIL"))).assertExists()
        back()
        tag("preview-week-13").assertIsDisplayed()
        tag("preview-course-card-1-9").assertDoesNotExist()
    }

    @Test fun previewDeleteTargetsThirteen() {
        tag("preview-course-card-1-9").performScrollTo().performClick()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.detail_delete)).performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.dialog_text_remove_from_week, 13, course.courseName)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.dialog_button_confirm_remove)).performClick()
        rule.waitUntil(20_000) { model.state.courses.none { it.seriesKey == course.seriesKey && 13 in it.weeks } }
        assertEquals(course.weeks - 13, model.state.courses.single { it.seriesKey == course.seriesKey }.weeks)
        tag("preview-week-13").assertIsDisplayed()
    }

    @Test fun selectionAndSettingsStackSurviveNarrowAndWideWindows() {
        leftCard(1).performScrollTo().performClick().assertIsSelected()
        leftCard(2).performClick().assertIsSelected()
        val left = scroll("schedule-scroll")
        resize(390)
        tag("course-table-screen").assertDoesNotExist()
        tag("page-COURSE_DETAIL").assertIsDisplayed()
        resize(1280)
        leftCard(2).assertIsSelected()
        assertEquals(left, scroll("schedule-scroll"), 1f)
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.overview_settings)).performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.settings_history)).performScrollTo().performClick()
        resize(390)
        tag("page-HISTORY").assertIsDisplayed()
        resize(1280)
        tag("page-HISTORY").assertIsDisplayed()
        back()
        tag("page-SETTINGS").assertIsDisplayed()
        back()
        tag("preview-week-13").assertIsDisplayed()
        assertEquals(left, scroll("schedule-scroll"), 1f)
    }
}
