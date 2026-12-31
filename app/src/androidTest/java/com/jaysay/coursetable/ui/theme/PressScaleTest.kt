package com.jaysay.coursetable.ui.theme

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PressScaleTest {
    @get:Rule val rule = createComposeRule()

    @Test fun releaseAndCancelRestoreScaleWithoutRemeasuringContent() {
        val source = MutableInteractionSource()
        var measures = 0
        rule.setContent {
            Box(Modifier.pressScale(source, pressedScale = 0.9f).layout { measurable, constraints ->
                measures++
                val child = measurable.measure(constraints)
                layout(child.width, child.height) { child.place(0, 0) }
            }) {
                Box(Modifier.size(80.dp).testTag("press-content"))
            }
        }
        fun width() = rule.onNodeWithTag("press-content").fetchSemanticsNode().boundsInRoot.width
        val rest = width()
        val initialMeasures = rule.runOnIdle { measures }
        for (cancel in listOf(false, true)) {
            val press = PressInteraction.Press(Offset.Zero)
            rule.runOnIdle { assertTrue(source.tryEmit(press)) }
            rule.waitForIdle()
            assertEquals(rest * 0.9f, width(), 1f)
            rule.runOnIdle {
                val end = if (cancel) PressInteraction.Cancel(press) else PressInteraction.Release(press)
                assertTrue(source.tryEmit(end))
            }
            rule.waitForIdle()
            assertEquals(rest, width(), 0.01f)
            rule.runOnIdle { assertEquals(initialMeasures, measures) }
        }
    }
}
