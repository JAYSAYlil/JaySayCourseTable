package com.jaysay.coursetable

import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.dp
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.ui.screen.*
import org.junit.Assert.*
import org.junit.Test

class ScheduleNavigationTest {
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
