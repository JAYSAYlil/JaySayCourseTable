package com.jaysay.coursetable.ui.screen

import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.ui.theme.Motion
import kotlin.math.abs

internal fun navigationSnapPage(current: Int, target: Int): Int? =
    if (abs(current - target) <= 3) null else target - target.compareTo(current)

@Composable
internal fun SyncSchedulePager(
    pager: PagerState, requested: Int, count: Int, active: Boolean, onSwipe: (Int) -> Unit
) {
    val target = requested.coerceIn(0, (count - 1).coerceAtLeast(0))
    val latestTarget by rememberUpdatedState(target)
    val report by rememberUpdatedState(onSwipe)
    val view = LocalView.current
    var programmaticTarget by remember(pager) { mutableStateOf<Int?>(null) }
    var lastReportedPage by remember(pager) { mutableIntStateOf(pager.settledPage) }

    LaunchedEffect(pager, target, count, active) {
        if (!active) return@LaunchedEffect
        if (pager.currentPage != target || pager.settledPage != target || pager.isScrollInProgress) {
            programmaticTarget = target
            try {
                navigationSnapPage(pager.currentPage, target)?.let { pager.scrollToPage(it) }
                pager.animateScrollToPage(target, animationSpec = Motion.interactiveCriticallyDamped())
                if (programmaticTarget == target) lastReportedPage = pager.settledPage
            } finally {
                if (programmaticTarget == target) programmaticTarget = null
            }
        } else {
            lastReportedPage = target
        }
    }
    LaunchedEffect(pager, active) {
        if (!active) return@LaunchedEffect
        snapshotFlow { pager.settledPage to pager.isScrollInProgress }.collect { (page, scrolling) ->
            if (programmaticTarget == null && !scrolling && page != lastReportedPage && page != latestTarget) {
                lastReportedPage = page
                report(page)
                view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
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
            (slideInHorizontally(Motion.interactiveCriticallyDamped()) { dir * (it / 3) } +
                fadeIn(Motion.eased(160)) + scaleIn(Motion.interactiveCriticallyDamped(), 0.94f)) togetherWith
                (slideOutHorizontally(Motion.eased(160)) { -dir * (it / 3) } +
                    fadeOut(Motion.exitEased(110)) + scaleOut(Motion.exitEased(110), 0.94f))
        }, label = "periodTitle"
    ) { period ->
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.5.dp, Alignment.CenterVertically)) {
            Text(period.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = (-0.2).sp,
                lineHeight = 18.sp, color = titleColor, maxLines = if (stacked) 2 else 1,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = TextOverflow.Ellipsis)
            Text(period.summary, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 13.sp,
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
    val press by animateFloatAsState(pressDirection, spring(0.7f, 900f), label = "capsulePress")

    LaunchedEffect(index) {
        val direction = capsuleDirection(previous, index)
        previous = index
        if (direction != 0f) {
            pageDirection = direction
            page.snapTo(1f)
            page.animateTo(0f, spring(0.58f, 480f))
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
        val scale = (1f - 0.015f * abs(press)) * (1f + 0.028f * confirmation.value)
        translationX = 5.dp.toPx() * page.value * pageDirection + 2.dp.toPx() * press
        scaleX = scale * (1f + 0.018f * pulse)
        scaleY = scale * (1f - 0.012f * pulse)
    }
}
