package com.jaysay.coursetable.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntSize
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * Hero 转场中断续接的种子进度测试：
 * 反向/重入必须从当前在途进度继续，而不是先跳到端点再重新起飞。
 */
class HeroTransitionSeedTest {

    @Before
    @After
    fun resetFlightState() {
        HeroRegistry.discardFlight()
        HeroRegistry.cardBounds.clear()
        HeroRegistry.cardCoords.clear()
        HeroRegistry.cardColors.clear()
    }

    private val card = Rect(20f, 300f, 100f, 430f)
    private val header = Rect(0f, 60f, 400f, 180f)

    /** 模拟可移动的布局，并统计实际取矩形的次数。 */
    private class Coordinates(var bounds: Rect) : LayoutCoordinates {
        var reads = 0
        override var isAttached = true
        override val size = IntSize(400, 800)
        override val parentCoordinates: LayoutCoordinates? = null
        override val parentLayoutCoordinates: LayoutCoordinates? = null
        override val providedAlignmentLines = emptySet<AlignmentLine>()
        override fun localBoundingBoxOf(sourceCoordinates: LayoutCoordinates, clipBounds: Boolean): Rect {
            reads++
            return bounds
        }
        override fun get(alignmentLine: AlignmentLine) = AlignmentLine.Unspecified
        override fun windowToLocal(relativeToWindow: Offset) = relativeToWindow
        override fun localToWindow(relativeToLocal: Offset) = relativeToLocal
        override fun localToRoot(relativeToLocal: Offset) = relativeToLocal
        override fun localPositionOf(sourceCoordinates: LayoutCoordinates, relativeToSource: Offset) = relativeToSource
    }

    @Test fun preloadedWeekCannotReplaceClickedCardOnReturn() {
        val source = Coordinates(card)
        val neighbor = Coordinates(card.translate(400f, 0f))
        HeroRegistry.registerCard("course", source, Color.White)
        HeroRegistry.beginForward("course", card, Color.White, source)
        HeroRegistry.registerHeader(Coordinates(header))
        HeroRegistry.registerCard("course", neighbor, Color.Black)
        source.bounds = card.translate(0f, 15f)
        assertEquals(0, source.reads)
        HeroRegistry.onLeaveDetail()
        val reverse = requireNotNull(HeroRegistry.request)
        assertFalse(reverse.forward)
        assertEquals(source.bounds, reverse.fromCard)
        assertEquals(Color.White, reverse.color)
        assertEquals(0, neighbor.reads)
    }

    @Test fun unavailableSourceUsesClickSnapshotEvenWhenAnotherCardIsVisible() {
        for (source in listOf(Coordinates(card).apply { isAttached = false },
            Coordinates(Rect.Zero), Coordinates(card.translate(-400f, 0f)), null)) {
            HeroRegistry.beginForward("course", card, Color.White, source)
            HeroRegistry.registerHeader(Coordinates(header))
            HeroRegistry.registerCard("course", Coordinates(card.translate(100f, 0f)), Color.White)
            HeroRegistry.onLeaveDetail()
            assertEquals(card, HeroRegistry.request?.fromCard)
        }
    }

    @Test fun dismissalReadsDraggedHeaderOnlyAtRelease() {
        val coords = Coordinates(header)
        HeroRegistry.beginForward("course", card, Color.White)
        HeroRegistry.registerHeader(coords)
        repeat(10) {
            coords.bounds = coords.bounds.translate(0f, 12f)
            HeroRegistry.registerHeader(coords)
        }
        assertEquals(header, HeroRegistry.headerBounds)
        assertEquals(1, coords.reads)
        HeroRegistry.onLeaveDetail()
        val reverse = requireNotNull(HeroRegistry.request)
        assertEquals(coords.bounds, reverse.toHeader)
        assertEquals(coords.bounds, HeroRegistry.seedRect(reverse))
        assertEquals(2, coords.reads)
        assertNull(HeroRegistry.headerBounds)
    }

    @Test fun discardedFlightIgnoresLateHeaderCallbacksAndCannotRestart() {
        val coords = Coordinates(header)
        HeroRegistry.beginForward("course", card, Color.White, Coordinates(card))
        HeroRegistry.registerHeader(coords)
        HeroRegistry.discardFlight()
        HeroRegistry.registerHeader(coords)
        HeroRegistry.onLeaveDetail()
        assertNull(HeroRegistry.request)
        assertNull(HeroRegistry.headerBounds)
        assertEquals(1, coords.reads)
    }

    private fun request(key: String, forward: Boolean) = HeroRegistry.HeroRequest(
        key = key,
        color = Color.White,
        fromCard = Rect.Zero,
        toHeader = null,
        forward = forward
    )

    @Test
    fun reverseMidFlightContinuesFromVisibleProgress() {
        // 正向飞到一半时用户按下返回：反向应从当前进度继续。
        HeroRegistry.lastFlightKey = "高数-1-2"
        HeroRegistry.lastProgress = 0.37f
        val seed = HeroRegistry.seedProgress(request("高数-1-2", forward = false))
        assertEquals(0.37f, seed, 0.0001f)
    }

    @Test
    fun reverseAfterCompletedForwardStartsAtOne() {
        HeroRegistry.lastFlightKey = "高数-1-2"
        HeroRegistry.lastProgress = 1f
        val seed = HeroRegistry.seedProgress(request("高数-1-2", forward = false))
        assertEquals(1f, seed, 0.0001f)
    }

    @Test
    fun forwardMidFlightSameCourseContinues() {
        // 反向飞到一半时再次点击同一张卡：正向从当前进度折返。
        HeroRegistry.lastFlightKey = "高数-1-2"
        HeroRegistry.lastProgress = 0.62f
        val seed = HeroRegistry.seedProgress(request("高数-1-2", forward = true))
        assertEquals(0.62f, seed, 0.0001f)
    }

    @Test
    fun forwardAfterCompletedFlightStartsAtZero() {
        HeroRegistry.lastFlightKey = "高数-1-2"
        HeroRegistry.lastProgress = 1f
        val seed = HeroRegistry.seedProgress(request("高数-1-2", forward = true))
        assertEquals(0f, seed, 0.0001f)
    }

    @Test
    fun forwardForDifferentCourseStartsAtZero() {
        // 上一次飞行属于另一门课：新课程从标准起点起飞，不继承旧进度。
        HeroRegistry.lastFlightKey = "高数-1-2"
        HeroRegistry.lastProgress = 0.5f
        val seed = HeroRegistry.seedProgress(request("英语-3-4", forward = true))
        assertEquals(0f, seed, 0.0001f)
    }

    @Test
    fun firstFlightStartsAtZero() {
        val seed = HeroRegistry.seedProgress(request("高数-1-2", forward = true))
        assertEquals(0f, seed, 0.0001f)
    }

    @Test fun changedEndpointsDoNotMoveTheVisibleRectangleAtInterruption() {
        HeroRegistry.lastFlightKey = "course"
        HeroRegistry.lastProgress = 0.4f
        val visible = Rect(20f, 110f, 230f, 370f)
        HeroRegistry.lastRect = visible
        val returning = HeroRegistry.HeroRequest("course", Color.White,
            Rect(0f, 500f, 100f, 600f), Rect(0f, 10f, 300f, 90f), false)
        assertEquals(visible, HeroRegistry.seedRect(returning))
    }
}
