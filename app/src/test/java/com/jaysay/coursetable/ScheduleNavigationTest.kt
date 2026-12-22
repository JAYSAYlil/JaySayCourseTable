package com.jaysay.coursetable

import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.dp
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.ui.screen.*
import org.junit.Assert.*
import org.junit.Test

class ScheduleNavigationTest {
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
