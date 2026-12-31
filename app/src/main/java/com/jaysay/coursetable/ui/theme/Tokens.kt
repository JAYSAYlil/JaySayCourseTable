
package com.jaysay.coursetable.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 统一形状体系：控件 12、卡片 18、面板 20、抽屉/弹窗 28。 */
object AppShapes {
    val small = RoundedCornerShape(12.dp)
    val medium = RoundedCornerShape(16.dp)
    val card = RoundedCornerShape(18.dp)
    val panel = RoundedCornerShape(20.dp)
    val sheet = RoundedCornerShape(28.dp)
    val input = RoundedCornerShape(14.dp)
}

/** 间距刻度：4 的倍数，页面边距 20，卡片内边距 16。 */
object AppSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 28.dp
    val screenH = 20.dp
    val cardInner = 16.dp
}

/** 可交互控件的统一尺寸；视觉尺寸可以更小，但点击反馈应尽量落在该范围内。 */
object AppSizes {
    val icon = 24.dp
    val compactControl = 44.dp
    val control = 48.dp
}

/** 弹簧仅用于几何变化；透明度与颜色使用 eased / exitEased。 */
object Motion {
    val enterEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val exitEasing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    val emphasized = enterEasing
    val standard = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    val exit = exitEasing

    const val DURATION_SHORT = 140
    const val DURATION_BASE = 220
    const val DURATION_LONG = 280

    fun <T> snappy(): SpringSpec<T> = spring(dampingRatio = 0.68f, stiffness = 620f)
    fun <T> interactive(): SpringSpec<T> = spring(dampingRatio = 0.78f, stiffness = 460f)
    fun <T> interactiveCriticallyDamped(): SpringSpec<T> =
        spring(dampingRatio = 1f, stiffness = 500f)
    fun <T> page(): SpringSpec<T> = spring(dampingRatio = 0.86f, stiffness = 340f)
    fun <T> momentum(): SpringSpec<T> = spring(dampingRatio = 0.74f, stiffness = 380f)

    fun <T> eased(duration: Int = DURATION_BASE): FiniteAnimationSpec<T> =
        tween(duration, easing = enterEasing)
    fun <T> exitEased(duration: Int = DURATION_SHORT): FiniteAnimationSpec<T> =
        tween(duration, easing = exitEasing)
}

/**
 * 按压反馈：按下瞬间缩小（不等抬手），抬起弹回；符合"反馈发生在按下时"准则。
 * 使用 [ModifierNodeElement] 懒创建动画对象与图形层：未按下时零 Animatable、零额外 graphicsLayer、
 * 零状态读取；仅在按压与回弹期间启用层变换，避免月视图/课表网格大量节点同时启动动画协程。
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
    pressedAlpha: Float = 0.93f
): Modifier = this then PressScaleElement(interactionSource, pressedScale, pressedAlpha)

private data class PressScaleElement(
    val interactionSource: InteractionSource,
    val pressedScale: Float,
    val pressedAlpha: Float
) : ModifierNodeElement<PressScaleNode>() {
    override fun create(): PressScaleNode = PressScaleNode(interactionSource, pressedScale, pressedAlpha)

    override fun update(node: PressScaleNode) {
        node.updateParams(interactionSource, pressedScale, pressedAlpha)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pressScale"
        properties["pressedScale"] = pressedScale
        properties["pressedAlpha"] = pressedAlpha
    }
}

private class PressScaleNode(
    private var interactionSource: InteractionSource,
    private var pressedScale: Float,
    private var pressedAlpha: Float
) : Modifier.Node(), LayoutModifierNode {
    private var scaleAnim: Animatable<Float, AnimationVector1D>? = null
    private var alphaAnim: Animatable<Float, AnimationVector1D>? = null
    private var animatingLayer by mutableStateOf(false)
    private var pressCount = 0
    private var collectJob: Job? = null
    private var scaleJob: Job? = null
    private var alphaJob: Job? = null

    override fun onAttach() {
        startCollecting()
    }

    override fun onDetach() {
        collectJob?.cancel()
        collectJob = null
        scaleJob?.cancel()
        scaleJob = null
        alphaJob?.cancel()
        alphaJob = null
        pressCount = 0
        scaleAnim = null
        alphaAnim = null
        animatingLayer = false
    }

    fun updateParams(
        newSource: InteractionSource,
        newScale: Float,
        newAlpha: Float
    ) {
        val sourceChanged = interactionSource !== newSource
        interactionSource = newSource
        pressedScale = newScale
        pressedAlpha = newAlpha
        if (sourceChanged && isAttached) {
            pressCount = 0
            animateToRest()
            startCollecting()
        }
    }

    private fun startCollecting() {
        collectJob?.cancel()
        collectJob = coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        val wasPressed = pressCount > 0
                        pressCount++
                        if (!wasPressed) animateToPressed()
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        val wasPressed = pressCount > 0
                        if (pressCount > 0) pressCount--
                        if (wasPressed && pressCount == 0) animateToRest()
                    }
                }
            }
        }
    }

    private fun animateToPressed() {
        val sAnim = scaleAnim ?: Animatable(1f).also { scaleAnim = it }
        val aAnim = alphaAnim ?: Animatable(1f).also { alphaAnim = it }
        animatingLayer = true
        scaleJob?.cancel()
        alphaJob?.cancel()
        scaleJob = coroutineScope.launch {
            sAnim.animateTo(pressedScale, Motion.eased(85))
        }
        alphaJob = coroutineScope.launch {
            aAnim.animateTo(pressedAlpha, Motion.eased(75))
        }
    }

    private fun animateToRest() {
        val sAnim = scaleAnim
        val aAnim = alphaAnim
        if (sAnim == null && aAnim == null) {
            animatingLayer = false
            return
        }
        scaleJob?.cancel()
        alphaJob?.cancel()
        scaleJob = coroutineScope.launch {
            sAnim?.animateTo(1f, Motion.snappy())
            finishIfIdle()
        }
        alphaJob = coroutineScope.launch {
            aAnim?.animateTo(1f, Motion.eased(150))
            finishIfIdle()
        }
    }

    private fun finishIfIdle() {
        if (pressCount > 0) return
        val sIdle = (scaleAnim?.isRunning != true) && (scaleAnim == null || scaleAnim?.value == 1f)
        val aIdle = (alphaAnim?.isRunning != true) && (alphaAnim == null || alphaAnim?.value == 1f)
        if (sIdle && aIdle) animatingLayer = false
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            if (!animatingLayer) {
                placeable.place(0, 0)
            } else {
                placeable.placeWithLayer(0, 0) {
                    val s = scaleAnim?.value ?: 1f
                    scaleX = s
                    scaleY = s
                    alpha = alphaAnim?.value ?: 1f
                }
            }
        }
    }
}
