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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import java.util.Calendar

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

/**
 * 以 State 形式提供当前分钟数。刷新会对齐到下一分钟边界，避免长期漂移，
 * 让进度线在课间/整点切换时也能稳定重绘。
 * 返回 State 而不是直接返回值，让读取 .value 的调用点各自建立订阅，
 * 避免在屏幕顶层读取导致整个课表每 30 秒重组一次。
 */
@Composable
internal fun rememberCurrentMinute(): State<Int> {
    fun nowMinute(): Int = Calendar.getInstance().let {
        it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE)
    }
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
    drag: WeekDrag? = null
) {
    val weekDrag = drag?.takeIf { viewMode == ScheduleViewMode.WEEK || viewMode == ScheduleViewMode.WORK_WEEK }
    val sections = remember(periodTimes) { buildSections(periodTimes) }
    val offsets = remember(periodTimes, cellHeight) { buildPeriodOffsets(periodTimes, cellHeight) }
    fun offsetFor(period: Int): Dp = offsets.getOrElse(period - 1) {
        periodOffset(period, sections, cellHeight)
    }
    // 只持有 State 引用而不读取 .value，本层不会随分钟刷新重组；
    // 订阅下移到时间线覆盖层与课程卡片内部。
    val currentMinuteState = rememberCurrentMinute()
    // 网格不再叠加半透明底色层：页面底色由屏幕层统一绘制，
    // 自定义背景壁纸直接透出，课程卡片自身的不透明度保证可读性。
    val gridBackground = Color.Transparent
    // 上午/下午/晚上那一行的底：与搜索框同用主题色浅染的中性框令牌，
    // 此前是硬编码冷灰，换主题色后仍泛绿。
    val sectionBackground = MaterialTheme.colorScheme.surfaceVariant
    // 分组标签（上午/下午/晚上）必须跟主题色走：此前直接取品牌青绿常量，换色后会留在绿色。
    val sectionText = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
    val isTodayVisible = currentWeek == todayWeek
    val totalHeight = remember(periodTimes, cellHeight) { cellHeight * periodTimes.size + 20.dp * sections.size }
    val byDay = remember(courses) {
        courses.groupBy { it.course.dayOfWeek }.mapValues { (_, entries) ->
            entries.sortedBy { it.course.startPeriod }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // 课程卡片实际可用宽度按列数摊分，是信息密度与字号档位的依据；
        // 替代旧版“按课程名字符总数缩小字体”的估算方式。
        val columnWidth = (maxWidth - timeWidth) / visibleDays.size.coerceAtLeast(1)
    val geometry = remember(visibleDays) { GridGeometry() }
    drag?.RegisterGrid(preview, currentWeek, geometry, offsets, cellHeight)
    Row(modifier = Modifier.fillMaxWidth().background(gridBackground).onGloballyPositioned { coordinates ->
        geometry.recordGrid(coordinates)
    }) {
        // 在组合上下文取色，供 Canvas 绘制闭包使用（DrawScope 不能访问 @Composable 属性）。
        val gridPrimary = MaterialTheme.colorScheme.primary
        val gridOutline = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f)
        val todayHighlight = gridPrimary.copy(alpha = if (dark) 0.10f else 0.05f)
        val daySectionBg = sectionBackground.copy(alpha = 0.86f)
        Column(modifier = Modifier.width(timeWidth)) {
            sections.forEach { section ->
                Box(
                    modifier = Modifier.fillMaxWidth().height(20.dp).background(sectionBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(section.labelRes), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = sectionText)
                }
                section.periods.forEach periodLoop@{ period ->
                    val periodTime = periodTimes.getOrNull(period - 1) ?: return@periodLoop
                    Box(
                        modifier = Modifier.fillMaxWidth().height(cellHeight)
                            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hideTimeSlots) {
                            // 不显示时间段模式：整列只留节数，去掉时间轴承、分隔线与“节”字样。
                            // 元素越少栏位才能收得越窄，视觉上也比“节数 + 空荡的时间轴承”干净。
                            Text(
                                period.toString(),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        } else {
                            // 时间栏保持轻量：用一条品牌色时间轴承接节次和时间，
                            // 避免每个格子都套一张独立卡片，保证课表网格的连续性。
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.52f))
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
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
                                            stringResource(R.string.course_period_suffix),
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
                                    Box(
                                        modifier = Modifier
                                            .width(18.dp)
                                            .height(1.dp)
                                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                                    )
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
                    // 背景高亮、分区标题条、网格线与当前时间线一次绘制，
                    // 避免为每个节次格创建组合节点；时间线只重绘不重组。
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

                    // 网格视觉元素由 Canvas 批量绘制；空白节次仍保留独立可点击语义节点，
                    // 确保 TalkBack 用户能定位到具体星期和节次，而不是只能读到整列。
                    for (index in periodTimes.indices) {
                        val period = index + 1
                        if (!preview && period !in occupiedPeriods) {
                            val emptyCellDescription = stringResource(
                                R.string.course_empty_cell_desc,
                                TimeUtils.getDayName(day),
                                period
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(cellHeight)
                                    .offset(y = offsetFor(period))
                                    .clickable { onEmptyCellClick(day, period) }
                                    .semantics { contentDescription = emptyCellDescription }
                            )
                        }
                    }

                    entries.forEach { entry ->
                        val course = entry.course
                        val start = course.startPeriod.coerceIn(1, periodTimes.size.coerceAtLeast(1))
                        val end = course.endPeriod.coerceIn(start, periodTimes.size.coerceAtLeast(start))
                        val y = offsetFor(start)
                        val bottom = offsetFor(end) + cellHeight
                        // colorMap 已是“应用自定义预设色后的最终色”，与月视图/详情同源。
                        val cardColor = colorMap[course.uniqueKey] ?: colorMap[course.courseName]
                            ?: (if (dark) DarkCourseColors else CourseColors).first()
                        val startMinute = periodTimes.getOrNull(start - 1)?.start?.let(TimeUtils::parseMinuteOfDay)
                        val endMinute = periodTimes.getOrNull(end - 1)?.end?.let(TimeUtils::parseMinuteOfDay)
                        CourseCard(
                            course = course,
                            dragModifier = weekDrag?.run { Modifier.cardInput(entry, currentWeek, cardColor, viewMode, hasCustomBackground, dark, columnWidth, weekCardCompactInfo) } ?: Modifier,
                            modifier = Modifier.fillMaxWidth().height(bottom - y).offset(y = y).padding(1.dp),
                            background = cardColor,
                            isCurrentProvider = {
                                // 在卡片自身作用域读取分钟状态：每 30 秒只重组发生状态变化的卡片。
                                isTodayColumn && startMinute != null && endMinute != null &&
                                    currentMinuteState.value >= startMinute &&
                                    currentMinuteState.value < endMinute
                            },
                            viewMode = viewMode,
                            hasCustomBackground = hasCustomBackground,
                            dark = dark,
                            columnWidth = columnWidth,
                            compactInfo = weekCardCompactInfo,
                            timeRange = listOfNotNull(periodTimes.getOrNull(start - 1)?.start, periodTimes.getOrNull(end - 1)?.end).joinToString("–"),
                            preview = preview,
                            selected = selectedKey == course.uniqueKey,
                            useHero = useHero && !preview,
                            onClick = {
                                if (weekDrag?.shouldSuppressClick() != true) onCourseClick(course)
                            }
                        )
                    }

                    // 当前时间线必须在课程卡片之后绘制，否则会被卡片完全遮挡。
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
    onClick: () -> Unit
) {
    // 在卡片作用域内读取分钟状态：只有状态发生变化的卡片才随分钟刷新重组。
    val isCurrent = isCurrentProvider()
    val enhancedContrast = LocalEnhancedContrast.current
    // 圆角归入形状令牌：周/五天列卡片用 small(12dp)，单日宽卡片用 input(14dp)。
    val shape = if (viewMode == ScheduleViewMode.WEEK) AppShapes.small else AppShapes.input
    val compactWeekCard = viewMode == ScheduleViewMode.WEEK && course.periodSpan == 1
    // 信息密度按实际列宽与系统字体缩放分档：大字体等效于更窄的列。
    // 放不下时先减少同时显示的信息（教师进入详情），而不是把字号压到不可读；
    // 周视图字号下限 9sp/8sp，不再出现 7sp 的辅助文字。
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
        // MONTH 不渲染课程卡片（月视图走 MonthGrid），分支仅为 when 穷尽性补齐。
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
    // 紧凑信息档：用户偏好，或窄列自动降级——只保留课程名与教室，教师进入详情。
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
    // 明确的省略标记：放不下的内容在课程详情中完整可读。
    val cardOverflow = TextOverflow.Ellipsis
    val description = listOf(course.courseName, course.teacher, course.classroom)
        .filter { it.isNotBlank() }
        .plus(stringResource(R.string.course_card_view_details))
        .joinToString("，")
    val (titleColor, subColor) = remember(background, dark, hasCustomBackground, enhancedContrast) {
        courseCardTextColors(background, dark, hasCustomBackground, enhancedContrast)
    }
    val baseBorder = remember(background, dark, enhancedContrast) {
        courseCardBorderColor(background, dark, enhancedContrast)
    }
    // 当前正在上的课：描边平滑过渡到品牌色并加重阴影，形成呼吸感高亮。
    val borderColor by animateColorAsState(
        targetValue = if (isCurrent) MaterialTheme.colorScheme.primary else baseBorder,
        animationSpec = Motion.eased(),
        label = "courseCardBorder"
    )
    // 填充停止点是渲染与对比度测试共享的单一来源（ui.theme/courseCardFillStops）：
    // 浅色保持平面透明玻璃，深色使用顶部高光、中段基色、底部压暗的三段渐变。
    val cardFillStops = remember(background, dark, hasCustomBackground) {
        courseCardFillStops(background, dark, hasCustomBackground)
    }
    val cardFill = remember(dark, cardFillStops) {
        // Compose 的渐变至少需要两个停止点；浅色模式是 3.4.12 的纯透明玻璃，
        // 复制同色端点以保留单色视觉，不引入肉眼可见的渐变。
        val stops = if (cardFillStops.size == 1) {
            listOf(0f to cardFillStops.single().second, 1f to cardFillStops.single().second)
        } else cardFillStops
        Brush.verticalGradient(colorStops = stops.toTypedArray())
    }
    // 左右必须等距：此前 start 恒比 end 多 1dp，文字块整体偏右，右侧看着空、左侧看着挤。
    // 取值原则是「横向留白总量严格小于改前」——旧值周视图 4+3=7、其余 7+6=13——
    // 否则光是补齐对称就会反过来吃掉文字宽度。单日视图列宽足够，才保留较宽的 6dp。
    // 纵向维持原行距（上下不对称是有意的：顶部留出行高呼吸，底部收紧）。
    val horizontalContentPadding = if (viewMode == ScheduleViewMode.DAY) 6.dp else 3.dp
    val contentPadding = PaddingValues(
        start = horizontalContentPadding,
        top = 5.dp,
        end = horizontalContentPadding,
        bottom = 4.dp
    )
    val cardInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    // Hero 转场卡片端：布局回调把「可见卡片」的 root bounds 与底色快照进注册表；
    // 点击瞬间由注册表发起 overlay 飞行。bounds 只在点击时被消费，
    // 滚动/翻页与进行中的动画完全解耦（替代 sharedBounds 的实时跟踪）。
    val rootView = LocalView.current
    Box(
        modifier = modifier
            .then(dragModifier)
            .testTag((if (preview) "preview-" else "") + "course-card-${course.dayOfWeek}-${course.startPeriod}")
            .semantics { this.selected = selected }
            .onGloballyPositioned { coords ->
                if (!useHero) return@onGloballyPositioned
                val rect = coords.boundsInRoot()
                // 只记录视口内的卡片：Pager 相邻周页的同 series 卡片位于屏外，不能覆盖可见位置。
                val visible = rect.left < rootView.width && rect.right > 0f &&
                    rect.top < rootView.height && rect.bottom > 0f
                if (visible) {
                    HeroRegistry.cardBounds[course.seriesKey] = rect
                    HeroRegistry.cardColors[course.seriesKey] = background
                }
            }
            .pressScale(cardInteraction, 0.96f)
            // 普通课程降低阴影减少视觉竞争；正在上的课以更重的阴影 + 品牌描边突出。
            .shadow(
                elevation = when {
                    isCurrent -> 8.dp
                    dark -> 3.dp
                    else -> 1.5.dp
                },
                shape = shape,
                clip = false
            )
            .clip(shape)
            .background(cardFill, shape)
            .border(
                if (selected) 3.dp else if (isCurrent) 1.6.dp else 0.75.dp,
                if (selected) MaterialTheme.colorScheme.primary else borderColor,
                shape
            )
            .clickable(interactionSource = cardInteraction, indication = null) {
                if (useHero) HeroRegistry.beginForward(course.seriesKey)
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
