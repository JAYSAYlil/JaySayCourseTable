package com.jaysay.coursetable.ui.screen

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.model.ResolvedDateCourse
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.data.preferences.PeriodTime
import com.jaysay.coursetable.ui.theme.AppShapes
import com.jaysay.coursetable.ui.theme.CourseColors
import com.jaysay.coursetable.ui.theme.DarkBackground
import com.jaysay.coursetable.ui.theme.DarkCourseColors
import com.jaysay.coursetable.ui.theme.LocalEnhancedContrast
import com.jaysay.coursetable.ui.theme.Motion
import com.jaysay.coursetable.ui.theme.courseCardBorderColor
import com.jaysay.coursetable.ui.theme.courseCardFillStops
import com.jaysay.coursetable.ui.theme.courseCardTextColors
import com.jaysay.coursetable.ui.theme.pressScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import com.jaysay.coursetable.ui.components.HeroRegistry
import com.jaysay.coursetable.util.TimeUtils
import kotlinx.coroutines.delay
import java.time.LocalTime

private data class Section(@param:StringRes val labelRes: Int, val periods: List<Int>)

private fun buildSections(periodTimes: List<PeriodTime>): List<Section> {
    val total = periodTimes.size
    if (total == 0) return emptyList()
    val morningEnd = minOf(4, total)
    val afternoonEnd = minOf(8, total)
    return buildList {
        add(Section(R.string.course_section_morning, (1..morningEnd).toList()))
        if (afternoonEnd > morningEnd) add(Section(R.string.course_section_afternoon, (morningEnd + 1..afternoonEnd).toList()))
        if (total > afternoonEnd) add(Section(R.string.course_section_evening, (afternoonEnd + 1..total).toList()))
    }
}

private fun periodOffset(period: Int, sections: List<Section>, cellHeight: Dp): Dp {
    var offset = 0.dp
    for (section in sections) {
        offset += 20.dp
        if (period in section.periods) {
            return offset + cellHeight * (period - section.periods.first())
        }
        offset += cellHeight * section.periods.size
    }
    return offset
}

/** Keeps the original offset formula while evaluating each grid position once per layout input. */
internal fun buildPeriodOffsets(periodTimes: List<PeriodTime>, cellHeight: Dp): List<Dp> {
    val sections = buildSections(periodTimes)
    // Include the one-past-end position used by empty schedules and out-of-range fallback paths.
    return (1..(periodTimes.size + 1)).map { periodOffset(it, sections, cellHeight) }
}

internal val LocalCurrentMinuteState = staticCompositionLocalOf<State<Int>?> { null }

/**
 * 复用宿主提供的共享分钟状态，避免每个 Pager 邻页都独立启动一个 LaunchedEffect 定时协程。
 * 在独立预览或测试环境下未注入宿主时回退到 [rememberCurrentMinute]。
 */
@Composable
internal fun rememberSharedCurrentMinute(): State<Int> = LocalCurrentMinuteState.current ?: rememberCurrentMinute()

/**
 * 以 State 形式提供当前分钟数。刷新会对齐到下一分钟边界，避免长期漂移，
 * 让进度线在课间/整点切换时也能稳定重绘。
 * 返回 State 而不是直接返回值，让读取 .value 的调用点各自建立订阅，
 * 避免在屏幕顶层读取导致整个课表每 30 秒重组一次。
 */
@Composable
internal fun rememberCurrentMinute(): State<Int> {
    fun nowMinute(): Int = LocalTime.now().let { it.hour * 60 + it.minute }
    val minuteState = remember { mutableIntStateOf(nowMinute()) }
    LaunchedEffect(Unit) {
        while (true) {
            minuteState.intValue = nowMinute()
            val now = System.currentTimeMillis()
            val untilNextMinute = (60_000L - (now % 60_000L)).coerceIn(1_000L, 60_000L)
            delay(untilNextMinute)
        }
    }
    return minuteState
}

/**
 * 返回当前正在上课的节次索引与节内进度。
 *
 * 课程连续跨节时，课间仍然不属于任何 [PeriodTime]，因此返回 null；这保证红线只在
 * 实际上课时间内出现，而不会把两节课之间的休息时间误判成课程进度。
 */
internal fun currentCourseProgressPosition(
    currentMinute: Int,
    periodTimes: List<PeriodTime>,
    dayCourses: List<Course>
): Pair<Int, Float>? {
    var activeIndex = -1
    var activeStart = 0
    var activeEnd = 0
    for ((index, period) in periodTimes.withIndex()) {
        val start = TimeUtils.parseMinuteOfDay(period.start)
        val end = TimeUtils.parseMinuteOfDay(period.end)
        if (start != null && end != null && end > start && currentMinute in start until end) {
            activeIndex = index
            activeStart = start
            activeEnd = end
            break
        }
    }
    if (activeIndex < 0) return null

    val periodNumber = activeIndex + 1
    val hasCourseNow = dayCourses.any { course ->
        periodNumber in course.startPeriod.coerceAtLeast(1)..course.endPeriod.coerceAtLeast(course.startPeriod)
    }
    if (!hasCourseNow) return null

    val fraction = ((currentMinute - activeStart).toFloat() /
        (activeEnd - activeStart)).coerceIn(0f, 1f)
    return activeIndex to fraction
}

@Composable
internal fun TableGrid(
    courses: List<ResolvedDateCourse>,
    colorMap: Map<String, Color>,
    visibleDays: List<Int>,
    timeWidth: Dp,
    cellHeight: Dp,
    currentWeek: Int,
    onCourseClick: (Course) -> Unit,
    onEmptyCellClick: (Int, Int) -> Unit,
    periodTimes: List<PeriodTime>,
    dark: Boolean,
    todayWeek: Int,
    todayDow: Int,
    viewMode: ScheduleViewMode,
    hasCustomBackground: Boolean,
    weekCardCompactInfo: Boolean = false,
    /** 开启后左侧节次栏只显示节数，不显示上课时间（栏位随之变窄）。 */
    hideTimeSlots: Boolean = false,
    preview: Boolean = false,
    selectedKey: String? = null,
    useHero: Boolean = true,
    drag: WeekDrag? = null,
    /** 已知宿主宽度时直接计算列宽，跳过 BoxWithConstraints 子组合开销。 */
    containerWidth: Dp? = null,
    /** 仅当前落稳可见页挂载空白节次点击/无障碍语义节点，通过 lambda 下沉订阅避免翻页中段重组 TableGrid。 */
    emptyCellsEnabled: () -> Boolean = { true }
) {
    val weekDrag = drag?.takeIf { viewMode == ScheduleViewMode.WEEK || viewMode == ScheduleViewMode.WORK_WEEK }
    val sections = remember(periodTimes) { buildSections(periodTimes) }
    val offsets = remember(periodTimes, cellHeight) { buildPeriodOffsets(periodTimes, cellHeight) }
    val periodStartMinutes = remember(periodTimes) {
        IntArray(periodTimes.size) { TimeUtils.parseMinuteOfDay(periodTimes[it].start) ?: -1 }
    }
    val periodEndMinutes = remember(periodTimes) {
        IntArray(periodTimes.size) { TimeUtils.parseMinuteOfDay(periodTimes[it].end) ?: -1 }
    }
    fun offsetFor(period: Int): Dp = offsets.getOrElse(period - 1) {
        periodOffset(period, sections, cellHeight)
    }
    // 只持有 State 引用而不读取 .value，本层不会随分钟刷新重组；
    // 订阅下移到今日列的时间线覆盖层与今日列课程卡片内部。
    val currentMinuteState = rememberSharedCurrentMinute()
    val gridBackground = Color.Transparent
    val sectionBackground = MaterialTheme.colorScheme.surfaceVariant
    val sectionText = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
    val isTodayVisible = currentWeek == todayWeek
    val totalHeight = remember(periodTimes, cellHeight) { cellHeight * periodTimes.size + 20.dp * sections.size }
    val byDay = remember(courses) {
        courses.groupBy { it.course.dayOfWeek }.mapValues { (_, entries) ->
            entries.sortedBy { it.course.startPeriod }
        }
    }

    val renderContent: @Composable (Dp) -> Unit = { totalWidth ->
        // 课程卡片实际可用宽度按列数摊分，是信息密度与字号档位的依据。
        val columnWidth = (totalWidth - timeWidth) / visibleDays.size.coerceAtLeast(1)
        val geometry = remember(visibleDays) { GridGeometry() }
        drag?.RegisterGrid(preview, currentWeek, geometry, offsets, cellHeight)
        Row(modifier = Modifier.fillMaxWidth().background(gridBackground).onGloballyPositioned { coordinates ->
            geometry.recordGrid(coordinates, drag?.active == true)
        }) {
            val gridPrimary = MaterialTheme.colorScheme.primary
            val gridOutline = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f)
            val timeBorderOutline = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
            val timeBarColor = gridPrimary.copy(alpha = 0.52f)
            val timeDividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            val todayHighlight = gridPrimary.copy(alpha = if (dark) 0.10f else 0.05f)
            val daySectionBg = sectionBackground.copy(alpha = 0.86f)
            val periodSuffix = stringResource(R.string.course_period_suffix)
            // 左侧节次栏合并装饰线与背景到单个 Canvas，大幅减少每一页的组合节点数。
            Box(modifier = Modifier.width(timeWidth).height(totalHeight)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 0.5.dp.toPx()
                    val halfStroke = stroke / 2f
                    val sectionH = 20.dp.toPx()
                    val cellH = cellHeight.toPx()
                    val barX = 4.dp.toPx()
                    val barW = 3.dp.toPx()
                    val barH = 48.dp.toPx()
                    val barCorner = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    val dividerW = 18.dp.toPx()
                    val dividerH = 1.dp.toPx()
                    val textAreaStart = barX + barW + 4.dp.toPx()
                    val dividerX = textAreaStart + ((size.width - 4.dp.toPx() - textAreaStart - dividerW) / 2f).coerceAtLeast(0f)

                    sections.forEach { section ->
                        val sectionTop = section.periods.firstOrNull()?.let { offsetFor(it) - 20.dp } ?: 0.dp
                        drawRect(sectionBackground, topLeft = Offset(0f, sectionTop.toPx()), size = Size(size.width, sectionH))
                        section.periods.forEach { period ->
                            if (period - 1 !in periodTimes.indices) return@forEach
                            val top = offsetFor(period).toPx()
                            drawRect(
                                timeBorderOutline,
                                topLeft = Offset(halfStroke, top + halfStroke),
                                size = Size((size.width - stroke).coerceAtLeast(0f), (cellH - stroke).coerceAtLeast(0f)),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke)
                            )
                            if (!hideTimeSlots) {
                                val barTop = top + (cellH - barH) / 2f
                                drawRoundRect(
                                    color = timeBarColor,
                                    topLeft = Offset(barX, barTop),
                                    size = Size(barW, barH),
                                    cornerRadius = barCorner
                                )
                                drawRect(
                                    color = timeDividerColor,
                                    topLeft = Offset(dividerX, top + cellH / 2f + 12.dp.toPx()),
                                    size = Size(dividerW, dividerH)
                                )
                            }
                        }
                    }
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    sections.forEach { section ->
                        Box(
                            modifier = Modifier.fillMaxWidth().height(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(stringResource(section.labelRes), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = sectionText)
                        }
                        section.periods.forEach periodLoop@{ period ->
                            val periodTime = periodTimes.getOrNull(period - 1) ?: return@periodLoop
                            Box(
                                modifier = Modifier.fillMaxWidth().height(cellHeight),
                                contentAlignment = Alignment.Center
                            ) {
                                if (hideTimeSlots) {
                                    Text(
                                        period.toString(),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(start = 11.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.Bottom,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                period.toString(),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                lineHeight = 16.sp
                                            )
                                            Text(
                                                periodSuffix,
                                                modifier = Modifier.padding(start = 1.dp, bottom = 1.dp),
                                                fontSize = 8.sp,
                                                lineHeight = 9.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            periodTime.start,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Medium,
                                            lineHeight = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Clip,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(1.dp))
                                        Text(
                                            periodTime.end,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Medium,
                                            lineHeight = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Clip,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            visibleDays.forEach { day ->
                key(day) {
                    val entries = byDay[day].orEmpty()
                    val dayCourses = remember(entries) { entries.map { it.course } }
                    val isTodayColumn = isTodayVisible && day == todayDow
                    val occupiedPeriods = remember(dayCourses) {
                        dayCourses.flatMap { it.startPeriod..it.endPeriod }.toSet()
                    }
                    Box(modifier = Modifier.weight(1f).height(totalHeight).onGloballyPositioned {
                        geometry.recordColumn(day, it)
                    }) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            if (isTodayColumn) {
                                drawRect(todayHighlight)
                            }
                            sections.forEach { section ->
                                val y = section.periods.firstOrNull()?.let {
                                    offsetFor(it) - 20.dp
                                } ?: 0.dp
                                drawRect(
                                    daySectionBg,
                                    topLeft = Offset(0f, y.toPx()),
                                    size = Size(size.width, 20.dp.toPx())
                                )
                            }
                            val stroke = 0.5.dp.toPx()
                            periodTimes.indices.forEach { index ->
                                val y = offsetFor(index + 1).toPx()
                                drawLine(gridOutline, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke)
                            }
                            drawLine(
                                gridOutline,
                                Offset(0f, size.height - stroke / 2f),
                                Offset(size.width, size.height - stroke / 2f),
                                strokeWidth = stroke
                            )
                        }

                        // 仅在独立子组件内订阅落稳态并挂载空白节次格，翻页全过程零重组 TableGrid。
                        if (!preview) {
                            EmptyCellsLayer(
                                day = day,
                                periodTimes = periodTimes,
                                occupiedPeriods = occupiedPeriods,
                                cellHeight = cellHeight,
                                offsets = offsets,
                                sections = sections,
                                enabledProvider = emptyCellsEnabled,
                                onEmptyCellClick = onEmptyCellClick
                            )
                        }

                        val fallbackPalette = if (dark) DarkCourseColors else CourseColors
                        entries.forEach { entry ->
                            val course = entry.course
                            val start = course.startPeriod.coerceIn(1, periodTimes.size.coerceAtLeast(1))
                            val end = course.endPeriod.coerceIn(start, periodTimes.size.coerceAtLeast(start))
                            val y = offsetFor(start)
                            val bottom = offsetFor(end) + cellHeight
                            val cardColor = colorMap[course.uniqueKey] ?: colorMap[course.courseName]
                                ?: fallbackPalette.first()
                            val startMinute = periodStartMinutes.getOrNull(start - 1)?.takeIf { it >= 0 }
                            val endMinute = periodEndMinutes.getOrNull(end - 1)?.takeIf { it >= 0 }
                            val timeRange = if (viewMode == ScheduleViewMode.DAY) {
                                val s = periodTimes.getOrNull(start - 1)?.start
                                val e = periodTimes.getOrNull(end - 1)?.end
                                when {
                                    s != null && e != null -> "$s–$e"
                                    s != null -> s
                                    e != null -> e
                                    else -> ""
                                }
                            } else ""
                            CourseCard(
                                course = course,
                                dragModifier = weekDrag?.run { Modifier.cardInput(entry, currentWeek, cardColor, viewMode, hasCustomBackground, dark, columnWidth, weekCardCompactInfo) } ?: Modifier,
                                modifier = Modifier.fillMaxWidth().height(bottom - y).offset(y = y).padding(1.dp),
                                background = cardColor,
                                isTodayColumn = isTodayColumn,
                                isCurrentProvider = {
                                    isTodayColumn && startMinute != null && endMinute != null &&
                                        currentMinuteState.value >= startMinute &&
                                        currentMinuteState.value < endMinute
                                },
                                viewMode = viewMode,
                                hasCustomBackground = hasCustomBackground,
                                dark = dark,
                                columnWidth = columnWidth,
                                compactInfo = weekCardCompactInfo,
                                timeRange = timeRange,
                                preview = preview,
                                selected = selectedKey == course.uniqueKey,
                                useHero = useHero && !preview,
                                onClick = {
                                    if (weekDrag?.shouldSuppressClick() != true) onCourseClick(course)
                                }
                            )
                        }

                        if (isTodayColumn) {
                            CurrentTimeLineOverlay(
                                currentMinuteState = currentMinuteState,
                                periodTimes = periodTimes,
                                sections = sections,
                                offsets = offsets,
                                cellHeight = cellHeight,
                                dark = dark,
                                dayCourses = dayCourses
                            )
                        }
                    }
                }
            }
        }
    }

    if (containerWidth != null) {
        renderContent(containerWidth)
    } else {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            renderContent(maxWidth)
        }
    }
}

/**
 * 空白节次点击与无障碍层：独立订阅 [enabledProvider]，翻页拖过中线与惯性滑行期间不触发
 * TableGrid 重组，仅在翻页落稳后按需挂载或释放当前页空白格。
 */
@Composable
private fun EmptyCellsLayer(
    day: Int,
    periodTimes: List<PeriodTime>,
    occupiedPeriods: Set<Int>,
    cellHeight: Dp,
    offsets: List<Dp>,
    sections: List<Section>,
    enabledProvider: () -> Boolean,
    onEmptyCellClick: (Int, Int) -> Unit
) {
    val enabled by remember(enabledProvider) { derivedStateOf { enabledProvider() } }
    if (!enabled) return
    val dayName = TimeUtils.getDayName(day)
    for (index in periodTimes.indices) {
        val period = index + 1
        if (period !in occupiedPeriods) {
            val emptyCellDescription = stringResource(
                R.string.course_empty_cell_desc,
                dayName,
                period
            )
            val topOffset = offsets.getOrElse(period - 1) {
                periodOffset(period, sections, cellHeight)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cellHeight)
                    .offset(y = topOffset)
                    .clickable(interactionSource = null, indication = null) {
                        onEmptyCellClick(day, period)
                    }
                    .semantics { contentDescription = emptyCellDescription }
            )
        }
    }
}

/**
 * 当前时间线覆盖层：在此组件作用域读取分钟状态，
 * 每分钟只重组并重绘这一条线，不带动网格与卡片。
 */
@Composable
private fun CurrentTimeLineOverlay(
    currentMinuteState: State<Int>,
    periodTimes: List<PeriodTime>,
    sections: List<Section>,
    offsets: List<Dp>,
    cellHeight: Dp,
    dark: Boolean,
    dayCourses: List<Course>
) {
    val currentMinute = currentMinuteState.value
    val lineColor = MaterialTheme.colorScheme.error
    Canvas(modifier = Modifier.fillMaxSize().zIndex(3f)) {
        val position = currentCourseProgressPosition(currentMinute, periodTimes, dayCourses)
        position?.let { (periodIndex, fraction) ->
            val lineY = ((offsets.getOrElse(periodIndex) { periodOffset(periodIndex + 1, sections, cellHeight) }) +
                cellHeight * fraction).toPx()
            val halo = if (dark) Color.Black.copy(alpha = 0.78f)
                else Color.White.copy(alpha = 0.9f)
            drawCircle(halo, radius = 6.dp.toPx(), center = Offset(6.dp.toPx(), lineY))
            drawLine(
                halo,
                Offset(10.dp.toPx(), lineY),
                Offset(size.width, lineY),
                strokeWidth = 4.dp.toPx()
            )
            drawCircle(lineColor, radius = 3.5.dp.toPx(), center = Offset(6.dp.toPx(), lineY))
            drawLine(
                lineColor,
                Offset(10.dp.toPx(), lineY),
                Offset(size.width, lineY),
                strokeWidth = 2.dp.toPx()
            )
        }
    }
}

@Composable
internal fun CourseCard(
    course: Course,
    modifier: Modifier,
    dragModifier: Modifier,
    background: Color,
    isCurrentProvider: () -> Boolean,
    viewMode: ScheduleViewMode,
    hasCustomBackground: Boolean,
    dark: Boolean,
    columnWidth: Dp,
    compactInfo: Boolean,
    timeRange: String,
    preview: Boolean,
    selected: Boolean,
    useHero: Boolean,
    isTodayColumn: Boolean = false,
    onClick: () -> Unit
) {
    val enhancedContrast = LocalEnhancedContrast.current
    val shape = if (viewMode == ScheduleViewMode.WEEK) AppShapes.small else AppShapes.input
    val compactWeekCard = viewMode == ScheduleViewMode.WEEK && course.periodSpan == 1
    val fontScale = LocalDensity.current.fontScale.coerceIn(0.8f, 3f)
    val effectiveColumn = columnWidth / fontScale
    val isWeekBased = viewMode == ScheduleViewMode.WEEK || viewMode == ScheduleViewMode.WORK_WEEK
    val titleSize = when (viewMode) {
        ScheduleViewMode.WEEK -> when {
            effectiveColumn >= 42.dp -> 10.5.sp
            effectiveColumn >= 34.dp -> 10.sp
            else -> 9.sp
        }
        ScheduleViewMode.WORK_WEEK -> if (effectiveColumn >= 52.dp) 13.sp else 11.5.sp
        ScheduleViewMode.DAY -> 16.sp
        ScheduleViewMode.MONTH -> 13.sp
    }
    val subSize = when (viewMode) {
        ScheduleViewMode.WEEK -> when {
            effectiveColumn >= 42.dp -> 8.5.sp
            effectiveColumn >= 34.dp -> 8.25.sp
            else -> 8.sp
        }
        ScheduleViewMode.WORK_WEEK -> if (effectiveColumn >= 52.dp) 10.5.sp else 9.sp
        ScheduleViewMode.DAY -> 12.sp
        ScheduleViewMode.MONTH -> 10.5.sp
    }
    val narrowColumn = isWeekBased && effectiveColumn < 34.dp
    val showTeacher = viewMode == ScheduleViewMode.DAY ||
        (!compactInfo && !narrowColumn && course.teacher.isNotBlank())
    val titleLines = when (viewMode) {
        ScheduleViewMode.WEEK -> if (compactWeekCard) 3 else (course.periodSpan + 2).coerceAtMost(6)
        ScheduleViewMode.WORK_WEEK -> if (course.periodSpan == 1) 3 else (course.periodSpan + 2).coerceAtMost(6)
        ScheduleViewMode.DAY -> 3
        ScheduleViewMode.MONTH -> 3
    }
    val classroomLines = when (viewMode) {
        ScheduleViewMode.WEEK -> if (compactWeekCard) 5 else (course.periodSpan + 3).coerceAtMost(8)
        ScheduleViewMode.WORK_WEEK -> if (course.periodSpan == 1) 6 else 7
        ScheduleViewMode.DAY -> 5
        ScheduleViewMode.MONTH -> 6
    }
    val teacherLines = when (viewMode) {
        ScheduleViewMode.WEEK -> 2
        ScheduleViewMode.WORK_WEEK -> 2
        ScheduleViewMode.DAY -> 3
        ScheduleViewMode.MONTH -> 2
    }
    val cardOverflow = TextOverflow.Ellipsis
    val viewDetailsSuffix = stringResource(R.string.course_card_view_details)
    val description = remember(course.courseName, course.teacher, course.classroom, viewDetailsSuffix) {
        buildString {
            if (course.courseName.isNotBlank()) append(course.courseName)
            if (course.teacher.isNotBlank()) {
                if (isNotEmpty()) append("，")
                append(course.teacher)
            }
            if (course.classroom.isNotBlank()) {
                if (isNotEmpty()) append("，")
                append(course.classroom)
            }
            if (isNotEmpty()) append("，")
            append(viewDetailsSuffix)
        }
    }
    val (titleColor, subColor) = remember(background, dark, hasCustomBackground, enhancedContrast) {
        courseCardTextColors(background, dark, hasCustomBackground, enhancedContrast)
    }
    val baseBorder = remember(background, dark, enhancedContrast) {
        courseCardBorderColor(background, dark, enhancedContrast)
    }
    // 仅今日列订阅分钟状态与高亮描边动画，其余 6 列卡片零动画状态、零分钟订阅。
    val isCurrent = if (isTodayColumn) isCurrentProvider() else false
    val borderColor = if (isTodayColumn) {
        animateColorAsState(
            targetValue = if (isCurrent) MaterialTheme.colorScheme.primary else baseBorder,
            animationSpec = Motion.eased(),
            label = "courseCardBorder"
        ).value
    } else baseBorder

    val cardFillStops = remember(background, dark, hasCustomBackground) {
        courseCardFillStops(background, dark, hasCustomBackground)
    }
    val solidCardColor = if (cardFillStops.size == 1) cardFillStops.single().second else null
    val cardBrush = if (solidCardColor == null) {
        remember(cardFillStops) {
            Brush.verticalGradient(colorStops = cardFillStops.toTypedArray())
        }
    } else null

    val horizontalContentPadding = if (viewMode == ScheduleViewMode.DAY) 6.dp else 3.dp
    val contentPadding = PaddingValues(
        start = horizontalContentPadding,
        top = 5.dp,
        end = horizontalContentPadding,
        bottom = 4.dp
    )
    val cardInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    // Hero 转场仅保存 LayoutCoordinates 引用，翻页/滚动零 boundsInRoot() 调用；点击瞬间按需计算。
    val cardCoordsRef = remember(course.seriesKey, useHero, background) { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(cardCoordsRef) {
        onDispose {
            cardCoordsRef[0]?.let { HeroRegistry.unregisterCard(course.seriesKey, it) }
        }
    }
    val backgroundModifier = if (solidCardColor != null) {
        Modifier.background(solidCardColor, shape)
    } else {
        Modifier.background(requireNotNull(cardBrush), shape)
    }
    Box(
        modifier = modifier
            .then(dragModifier)
            .testTag((if (preview) "preview-" else "") + "course-card-${course.dayOfWeek}-${course.startPeriod}")
            .semantics { this.selected = selected }
            .onGloballyPositioned { coords ->
                if (!useHero) return@onGloballyPositioned
                if (cardCoordsRef[0] !== coords) {
                    cardCoordsRef[0]?.let { HeroRegistry.unregisterCard(course.seriesKey, it) }
                    cardCoordsRef[0] = coords
                    HeroRegistry.registerCard(course.seriesKey, coords, background)
                }
            }
            .pressScale(cardInteraction, 0.96f)
            .graphicsLayer {
                this.shape = shape
                clip = true
                shadowElevation = when {
                    isCurrent -> 8.dp.toPx()
                    dark -> 2.dp.toPx()
                    else -> 0f
                }
            }
            .then(backgroundModifier)
            .border(
                if (selected) 3.dp else if (isCurrent) 1.6.dp else 0.75.dp,
                if (selected) MaterialTheme.colorScheme.primary else borderColor,
                shape
            )
            .clickable(interactionSource = cardInteraction, indication = null) {
                if (useHero) {
                    val liveRect = cardCoordsRef[0]?.takeIf { it.isAttached }?.boundsInRoot()
                    if (liveRect != null && !liveRect.isEmpty) {
                        HeroRegistry.beginForward(course.seriesKey, liveRect, background, cardCoordsRef[0])
                    } else {
                        HeroRegistry.beginForward(course.seriesKey)
                    }
                }
                onClick()
            }
            .semantics { contentDescription = description }
            .padding(contentPadding),
        contentAlignment = Alignment.TopStart
    ) {
        Column {
            Text(
                course.courseName,
                modifier = Modifier.fillMaxWidth(),
                fontWeight = FontWeight.Bold,
                fontSize = titleSize,
                maxLines = titleLines,
                softWrap = true,
                overflow = cardOverflow,
                color = titleColor,
                lineHeight = titleSize * 1.24f
            )
            if (viewMode == ScheduleViewMode.DAY) {
                Text(timeRange, modifier = Modifier.fillMaxWidth(), fontSize = 11.sp, lineHeight = 14.sp, color = subColor, maxLines = 1)
                if (course.classroom.isNotBlank()) {
                    Text(course.classroom, modifier = Modifier.fillMaxWidth(), fontSize = 14.sp, lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold, color = titleColor,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (showTeacher && course.teacher.isNotBlank()) {
                Text(
                    course.teacher,
                    modifier = Modifier.fillMaxWidth(),
                    fontSize = subSize,
                    maxLines = teacherLines,
                    softWrap = true,
                    overflow = cardOverflow,
                    color = subColor,
                    lineHeight = subSize * 1.3f
                )
            }
            if (course.classroom.isNotBlank() && viewMode != ScheduleViewMode.DAY) {
                Text(
                    course.classroom,
                    modifier = Modifier.fillMaxWidth(),
                    fontSize = subSize,
                    maxLines = classroomLines,
                    softWrap = true,
                    overflow = cardOverflow,
                    color = subColor,
                    lineHeight = subSize * 1.3f
                )
            }
        }
    }
}
