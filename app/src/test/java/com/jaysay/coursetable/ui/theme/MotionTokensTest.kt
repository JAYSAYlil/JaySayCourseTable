package com.jaysay.coursetable.ui.theme

import androidx.compose.ui.unit.dp
import com.jaysay.coursetable.ui.components.AppPanelShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTokensTest {
    @Test
    fun geometricSpringsAreElasticAndOrderedByStiffness() {
        val springs = listOf(
            Motion.page<Float>(), Motion.momentum<Float>(),
            Motion.interactive<Float>(), Motion.snappy<Float>()
        )
        springs.forEach { assertTrue(it.dampingRatio in 0.6f..0.95f) }
        springs.zipWithNext().forEach { (softer, firmer) ->
            assertTrue(softer.stiffness < firmer.stiffness)
        }
    }

    @Test
    fun layoutSpringIsCriticallyDamped() {
        assertEquals(1f, Motion.interactiveCriticallyDamped<Float>().dampingRatio, 0f)
    }

    @Test
    fun panelSpacingAndControlSizesStayConsistent() {
        assertEquals(AppShapes.panel, AppPanelShape)
        assertEquals(20.dp, AppSpacing.screenH)
        assertEquals(16.dp, AppSpacing.cardInner)
        assertEquals(48.dp, AppSizes.control)
        assertEquals(44.dp, AppSizes.compactControl)
    }
}
