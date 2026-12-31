package com.jaysay.coursetable

import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.dp
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.ui.screen.*
import org.junit.Assert.*
import org.junit.Test

class ScheduleNavigationTest {
    private val weekSync = WeekPagerSync(lastObservedTarget = 0, lastReportedPage = 0, completedSerial = 0)

    @Test fun lateFirstClickEchoCannotReplaceSecondCommand() {
        val clicks = WeekRequests(1).request(2).request(3)
        val late = clicks.observe(2, completedSerial = 1)
        assertEquals(2, late.serial)
        assertEquals(3, late.targetWeek)
        val page = weekPage(late.targetWeek, 20)
        val running = WeekPagerSync(lastObservedTarget = 2, lastReportedPage = 2)
        assertEquals(2, running.displayedPage(page, late.serial, 20) { 1 })
        assertFalse(running.copy(completedSerial = 2).needsNavigation(page, late.serial))
    }

    @Test fun latestEchoAndAnimationCanFinishInEitherOrder() {
        val clicks = WeekRequests(1).request(2).request(3)
        val confirmed = WeekRequests(sourceWeek = 3, serial = 2)
        val during = clicks.observe(2, null).observe(3, null)
        assertEquals(3, during.targetWeek)
        assertEquals(confirmed, during.observe(3, completedSerial = 2))
        val finished = clicks.observe(1, completedSerial = 2)
        assertEquals(3, finished.observe(2, completedSerial = 2).targetWeek)
        assertEquals(confirmed, finished.observe(3, completedSerial = 2))
    }

    @Test fun externalWeekTakesOverDuringAndAfterCommands() {
        val clicks = WeekRequests(1).request(2).request(3)
        val done = clicks.observe(3, completedSerial = 2)
        assertEquals(8, clicks.observe(8, null).targetWeek)
        assertEquals(8, done.observe(8, completedSerial = 2).targetWeek)
        // 模型合并回流后，第 2 周也可以再次作为外部目标。
        assertEquals(2, done.observe(2, completedSerial = 2).targetWeek)
        val sync = WeekPagerSync(2, 2, 2)
        val external = done.observe(8, completedSerial = 2)
        val target = weekPage(external.targetWeek, 20)
        assertTrue(sync.needsNavigation(target, external.serial))
        assertEquals(7, sync.displayedPage(target, external.serial, 20) { 2 })
    }

    @Test fun gestureReportAndItsEchoNeverIssueScrollCommands() {
        val settled = weekSync.copy(lastReportedPage = 3)
        val waiting = WeekRequests(1).report(4).observe(1, completedSerial = 0)
        val echo = waiting.observe(4, completedSerial = 0)
        for (request in listOf(waiting, echo)) {
            val target = weekPage(request.targetWeek, 20)
            assertFalse(settled.needsNavigation(target, request.serial))
            assertEquals(4, settled.displayedPage(target, request.serial, 20) { 4 })
        }
        assertEquals(WeekRequests(4), echo)
        assertEquals(5, waiting.request(5).observe(4, completedSerial = 0).targetWeek)
    }

    @Test fun returnToStartingWeekSurvivesOutstandingNextEcho() {
        val today = WeekRequests(1).request(2).request(1)
        assertEquals(1, today.observe(2, completedSerial = 1).targetWeek)
        assertTrue(weekSync.needsNavigation(0, today.serial))
        assertEquals(WeekRequests(1, 2), today.observe(1, completedSerial = 2))
    }

    @Test fun weekSwipeTracksEveryCrossingBeforeSettling() {
        for (current in listOf(0, 1, 2, 3, 4, 3, 2)) {
            assertEquals(current, weekSync.displayedPage(0, 0, 20) { current })
        }
    }

    @Test fun reversingHalfwayRestoresOriginalWeek() {
        assertEquals(1, weekSync.displayedPage(0, 0, 20) { 1 })
        assertEquals(0, weekSync.displayedPage(0, 0, 20) { 0 })
    }

    @Test fun settledWeekDoesNotSnapBackWhileWaitingForModel() {
        val pending = weekSync.copy(lastReportedPage = 4)
        assertFalse(pending.needsNavigation(0, 0))
        assertEquals(4, pending.displayedPage(0, 0, 20) { 4 })
        assertEquals(5, pending.displayedPage(0, 0, 20) { 5 })
    }

    @Test fun modelEchoDoesNotInterruptNextSwipe() {
        val pending = weekSync.copy(lastReportedPage = 4)
        assertFalse(pending.needsNavigation(4, 0))
        assertEquals(5, pending.displayedPage(4, 0, 20) { 5 })
        assertTrue(pending.copy(lastObservedTarget = 4).needsNavigation(0, 0))
    }

    @Test fun externalWeekAndReentryShowTargetOnFirstFrame() {
        val pending = weekSync.copy(lastReportedPage = 4)
        assertTrue(pending.needsNavigation(8, 0))
        assertEquals(8, pending.displayedPage(8, 0, 20) { 4 })
        val entering = WeekPagerSync()
        assertTrue(entering.needsNavigation(0, 3))
        assertEquals(0, entering.displayedPage(0, 3, 20) { 8 })
    }

    @Test fun commandToOriginalWeekTakesOverUnsettledSwipe() {
        assertEquals(1, weekSync.displayedPage(0, 0, 20) { 1 })
        assertTrue(weekSync.needsNavigation(0, 1))
        assertEquals(0, weekSync.displayedPage(0, 1, 20) { 1 })
    }

    @Test fun repeatedNextAndTodayIgnoreIntermediatePages() {
        var sync = weekSync
        for ((index, target) in listOf(1, 2, 3, 4, 0).withIndex()) {
            val serial = index + 1
            assertTrue(sync.needsNavigation(target, serial))
            assertEquals(target, sync.displayedPage(target, serial, 20) { index })
            sync = WeekPagerSync(target, target)
            assertEquals(target, sync.displayedPage(target, serial, 20) { error("动画期间不应读取中间页") })
        }
        assertEquals(1, sync.copy(completedSerial = 5).displayedPage(0, 5, 20) { 1 })
    }

    @Test fun weekPagesClampWhenSemesterShrinksOrInputIsInvalid() {
        assertEquals(0, weekPage(Int.MIN_VALUE, 20))
        assertEquals(2, weekPage(20, 3))
        assertEquals(0, weekPage(2, 0))
        assertEquals(2, weekSync.displayedPage(0, 0, 3) { 19 })
        assertEquals(2, weekSync.displayedPage(19, 1, 3) { 0 })
        assertEquals(0, weekSync.displayedPage(0, 0, 0) { -1 })
    }

    @Test fun monthCommandsShowTargetOnFirstFrameAndThroughoutAnimation() {
        assertEquals(5, displayedPagerPage(5, 1, null, 1, 7))
        assertEquals(5, displayedPagerPage(5, 1, 5, 4, 7))
        // 手滑尚未停稳时，按钮可直接点回上次回写的月份。
        assertEquals(1, displayedPagerPage(1, 1, 1, 2, 7))
        assertEquals(1, displayedPagerPage(1, 1, null, 1, 7))
    }

    @Test fun monthSwipeFollowsCurrentPageBeforeSettlingInBothDirections() {
        assertEquals(3, displayedPagerPage(2, 2, null, 3, 6))
        assertEquals(2, displayedPagerPage(2, 2, null, 2, 6))
        assertEquals(1, displayedPagerPage(2, 2, null, 1, 6))
    }

    @Test fun displayedPageStaysWithinSemesterAfterPageCountChanges() {
        assertEquals(2, displayedPagerPage(5, 0, 5, 0, 3))
        assertEquals(2, displayedPagerPage(1, 1, null, 5, 3))
        assertEquals(0, displayedPagerPage(0, 0, null, -1, 0))
    }

    @Test fun workWeekUsesTwoVerticalBars() {
        val icon = viewModeIcon(ScheduleViewMode.WORK_WEEK)
        assertNotEquals(viewModeIcon(ScheduleViewMode.WEEK), icon)
        assertSame(icon, viewModeIcon(ScheduleViewMode.WORK_WEEK))
        val nodes = (icon.root[0] as VectorPath).pathData
        assertEquals(2, nodes.count { it is PathNode.MoveTo })
        assertEquals(4, nodes.count { it is PathNode.VerticalTo })
    }

    @Test fun capsuleOnlyMovesForRealChanges() {
        assertEquals(0f, capsuleDirection(4, 4), 0f)
        assertEquals(-1f, capsuleDirection(4, 1), 0f)
        assertEquals(1f, capsuleDirection(4, 12), 0f)
    }

    @Test fun rulerIsCenteredBetweenCapsuleAndHeader() {
        assertEquals(12.dp, NavigationBottomPadding + RulerCenter)
        assertEquals(12.dp, RulerHeight - RulerCenter)
    }

    @Test fun animateDirectlyWithinThreePages() {
        for (page in 0..6) assertNull(navigationSnapPage(3, page))
    }

    @Test fun approachDistantTargetsFromEitherSide() {
        assertEquals(3, navigationSnapPage(0, 4))
        assertEquals(1, navigationSnapPage(19, 0))
    }
}
