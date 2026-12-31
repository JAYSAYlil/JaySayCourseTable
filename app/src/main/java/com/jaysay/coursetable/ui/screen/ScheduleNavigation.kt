package com.jaysay.coursetable.ui.screen

import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.ui.theme.Motion
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlin.math.abs

internal fun navigationSnapPage(current: Int, target: Int): Int? =
    if (abs(current - target) <= 3) null else target - target.compareTo(current)

internal fun displayedPagerPage(
    requested: Int,
    lastReported: Int,
    programmaticTarget: Int?,
    currentPage: Int,
    count: Int
): Int {
    val limit = (count - 1).coerceAtLeast(0)
    val target = requested.coerceIn(0, limit)
    return if (programmaticTarget != null || target != lastReported) target
    else currentPage.coerceIn(0, limit)
}

/** 只在月视图激活期间同步。回写停稳页不发起新导航，手势过半即更新表头。 */
@Composable
internal fun rememberSyncedMonthPage(
    pager: PagerState, requested: Int, requestSerial: Int, count: Int, onSettled: (Int) -> Unit
): Int {
    val target = requested.coerceIn(0, count - 1)
    val view = LocalView.current
    val report by rememberUpdatedState(onSettled)
    var lastReportedPage by remember(pager) { mutableIntStateOf(target) }
    var completedSerial by remember(pager) { mutableStateOf<Int?>(null) }
    // 在组合时判断，覆盖 LaunchedEffect 启动前的首帧，也覆盖手滑中点回原月。
    val programmaticTarget = target.takeIf { completedSerial != requestSerial || target != lastReportedPage }

    LaunchedEffect(pager, target, requestSerial) {
        if (programmaticTarget != null) {
            if (completedSerial == null) {
                if (pager.currentPage != target || pager.currentPageOffsetFraction != 0f) {
                    pager.scrollToPage(target)
                }
            } else {
                // 新命令打断当前手势。后续手势即使取消动画，也不会取消下方的页码监听。
                launch {
                    pager.stopScroll(MutatePriority.PreventUserInput)
                    navigationSnapPage(pager.currentPage, target)?.let { pager.scrollToPage(it) }
                    pager.animateScrollToPage(target, animationSpec = spring(dampingRatio = 1f, stiffness = 680f))
                }.join()
            }
            lastReportedPage = target
            completedSerial = requestSerial
        }

        var previous = pager.currentPage
        snapshotFlow { pager.currentPage to (if (pager.isScrollInProgress) null else pager.settledPage) }
            .collect { (current, settled) ->
                if (previous != current) {
                    previous = current
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                }
                if (settled != null && settled != lastReportedPage) {
                    lastReportedPage = settled
                    report(settled)
                }
            }
    }
    return displayedPagerPage(target, lastReportedPage, programmaticTarget, pager.currentPage, count)
}

internal fun weekPage(week: Int, count: Int): Int = week.coerceIn(1, count.coerceAtLeast(1)) - 1

/** 模型只回传周次。连点时记住尚未回流的周，允许父层合并多次更新。 */
internal data class WeekRequests(
    val sourceWeek: Int,
    val serial: Int = 0,
    val targetWeek: Int = sourceWeek,
    private val awaiting: Set<Int> = emptySet()
) {
    fun request(week: Int) = report(week).copy(serial = serial + 1)

    // 手势也会产生回流，但不发滚动命令。
    fun report(week: Int) = copy(targetWeek = week, awaiting = awaiting + week)

    fun observe(week: Int, completedSerial: Int?): WeekRequests {
        // 未发出的周次来自外部定位，即使动画还在进行也立即接管。
        if (week != sourceWeek && week != targetWeek && week !in awaiting) {
            return WeekRequests(week, serial)
        }
        // 动画和模型均已对齐，清掉被合并的旧请求，后续可正常定位到这些周。
        if (week == targetWeek && completedSerial == serial && awaiting.isNotEmpty()) {
            return WeekRequests(week, serial)
        }
        return if (week == sourceWeek) this else copy(sourceWeek = week, awaiting = awaiting - week)
    }
}

/** 手势落定后，父层可能下一帧才传回新周次。旧值和本次回流都不应启动滚动。 */
internal data class WeekPagerSync(
    val lastObservedTarget: Int? = null,
    val lastReportedPage: Int? = null,
    val completedSerial: Int? = null
) {
    fun needsNavigation(target: Int, requestSerial: Int): Boolean =
        requestSerial != completedSerial || (target != lastObservedTarget && target != lastReportedPage)

    inline fun displayedPage(target: Int, requestSerial: Int, count: Int, currentPage: () -> Int): Int =
        (if (needsNavigation(target, requestSerial)) target else currentPage()).coerceIn(0, count.coerceAtLeast(1) - 1)
}

@Composable
internal fun SyncWeekPager(
    pager: PagerState, target: Int, requestSerial: Int, state: MutableState<WeekPagerSync>, onSettled: (Int) -> Unit
) {
    val view = LocalView.current
    val report by rememberUpdatedState(onSettled)
    var sync by state

    // 命令与手势监听串行，旧命令取消时不能再写完成序号或上报中间停靠页。
    LaunchedEffect(pager, target, requestSerial) {
        if (sync.needsNavigation(target, requestSerial)) {
            val entering = sync.lastObservedTarget == null
            sync = WeekPagerSync(lastObservedTarget = target, lastReportedPage = target)
            // 手势可以中断子协程的动画，父协程仍继续监听后续落定。
            launch {
                if (!entering || pager.isScrollInProgress) pager.stopScroll(MutatePriority.PreventUserInput)
                if (entering) {
                    if (pager.currentPage != target || pager.currentPageOffsetFraction != 0f) {
                        pager.scrollToPage(target)
                    }
                } else {
                    navigationSnapPage(pager.currentPage, target)?.let { pager.scrollToPage(it) }
                    pager.animateScrollToPage(target, animationSpec = Motion.interactiveCriticallyDamped())
                }
            }.join()
            ensureActive()
            sync = sync.copy(completedSerial = requestSerial)
        } else {
            sync = sync.copy(lastObservedTarget = target)
        }

        var previous = pager.currentPage
        snapshotFlow { pager.currentPage to (if (pager.isScrollInProgress) null else pager.settledPage) }
            .collect { (current, settled) ->
                if (current != previous) {
                    previous = current
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                }
                if (settled != null && settled != sync.lastReportedPage) {
                    sync = sync.copy(lastReportedPage = settled)
                    report(settled)
                }
            }
    }
}

private data class Period(val mode: ScheduleViewMode, val index: Int, val title: String, val summary: String)

@Composable
internal fun PeriodTitle(
    modifier: Modifier, mode: ScheduleViewMode, index: Int, title: String, summary: String,
    titleColor: Color, summaryColor: Color, stacked: Boolean = false
) {
    AnimatedContent(
        Period(mode, index, title, summary), modifier.clipToBounds(),
        contentKey = { it.mode to it.index }, contentAlignment = Alignment.Center,
        transitionSpec = {
            val dir = if (targetState.index > initialState.index) 1 else -1
            val enter = slideInHorizontally(spring(dampingRatio = 0.92f, stiffness = 680f)) { dir * (it / 5) } +
                fadeIn(Motion.eased(130)) + scaleIn(spring(0.92f, 680f), 0.94f)
            val exit = slideOutHorizontally(Motion.eased(90)) { -dir * (it / 5) } +
                fadeOut(Motion.exitEased(90)) + scaleOut(Motion.exitEased(90), 0.94f)
            // 胶囊已固定尺寸并裁剪，切换标题时只过渡内容。
            (enter togetherWith exit) using null
        }, label = "periodTitle"
    ) { period ->
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.5.dp, Alignment.CenterVertically)) {
            Text(period.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = (-0.2).sp,
                lineHeight = 18.sp, color = titleColor, maxLines = if (stacked) 2 else 1,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = TextOverflow.Ellipsis)
            Text(period.summary,
                modifier = if (period.mode == ScheduleViewMode.MONTH) {
                    Modifier.fillMaxWidth().testTag("month-course-count")
                } else Modifier,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 13.sp,
                color = summaryColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

internal fun capsuleDirection(previous: Int, index: Int) = index.compareTo(previous).toFloat()

@Composable
internal fun Modifier.capsuleMotion(index: Int, highlighted: Boolean, pressDirection: Float): Modifier {
    var previous by remember { mutableIntStateOf(index) }
    var wasHighlighted by remember { mutableStateOf(highlighted) }
    var pageDirection by remember { mutableFloatStateOf(0f) }
    val page = remember { Animatable(0f) }
    val confirmation = remember { Animatable(0f) }
    val pressState = animateFloatAsState(pressDirection, spring(0.7f, 900f), label = "capsulePress")

    LaunchedEffect(index) {
        val direction = capsuleDirection(previous, index)
        previous = index
        if (direction != 0f) {
            pageDirection = direction
            page.snapTo(1f)
            page.animateTo(0f, spring(0.64f, 640f))
        }
    }
    LaunchedEffect(highlighted) {
        val entered = highlighted && !wasHighlighted
        wasHighlighted = highlighted
        if (entered) {
            confirmation.snapTo(1f)
            confirmation.animateTo(0f, spring(0.56f, 440f))
        } else confirmation.snapTo(0f)
    }
    return graphicsLayer {
        val pulse = page.value
        val press = pressState.value
        val scale = (1f - 0.015f * abs(press)) * (1f + 0.028f * confirmation.value)
        translationX = 5.dp.toPx() * page.value * pageDirection + 2.dp.toPx() * press
        scaleX = scale * (1f + 0.018f * pulse)
        scaleY = scale * (1f - 0.012f * pulse)
    }
}
