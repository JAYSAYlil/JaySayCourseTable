
package com.jaysay.coursetable.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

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

/** 按压反馈：按下瞬间缩小（不等抬手），抬起弹回；符合"反馈发生在按下时"准则。 */
@Composable
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
    pressedAlpha: Float = 0.93f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (pressed) Motion.eased(85) else Motion.snappy(),
        label = "pressScale"
    )
    val opacity by animateFloatAsState(
        if (pressed) pressedAlpha else 1f, Motion.eased(if (pressed) 75 else 150), label = "pressAlpha"
    )
    // 缩放经 graphicsLayer 读取：缩放变化只触发重绘（层属性更新），不触发重组。
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        alpha = opacity
    }
}
