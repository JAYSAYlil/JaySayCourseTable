@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.jaysay.coursetable.ui.components
import com.jaysay.coursetable.ui.components.AppModalBottomSheet as ModalBottomSheet
import com.jaysay.coursetable.ui.components.AppButton as Button
import com.jaysay.coursetable.ui.components.AppTextButton as TextButton
import com.jaysay.coursetable.ui.components.AppIconButton as IconButton

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jaysay.coursetable.R
import com.jaysay.coursetable.ui.theme.AppShapes
import com.jaysay.coursetable.ui.theme.AppSizes
import com.jaysay.coursetable.ui.theme.AppSpacing
import com.jaysay.coursetable.ui.theme.Motion
import com.jaysay.coursetable.ui.theme.pressScale
import kotlinx.coroutines.flow.filterNotNull
import kotlin.math.abs
import java.time.LocalDate
import java.time.YearMonth

private val HourValues = (0..23).toList()
private val MinuteValues = (0..59).toList()

/** 应用自己的月历面板，不依赖系统或 Material 日期弹窗。 */
@Composable
fun AppDatePickerSheet(
    initialDate: LocalDate,
    title: String,
    confirmLabel: String,
    cancelLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    var selectedDate by remember(initialDate) { mutableStateOf(initialDate) }
    var visibleMonth by remember(initialDate) { mutableStateOf(YearMonth.from(initialDate)) }
    var transitionDirection by remember { mutableIntStateOf(1) }

    AppPickerSheet(tag = "semester-date-picker-sheet", onDismiss = onDismiss) { requestDismiss ->
        PickerTitle(title)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = {
                    transitionDirection = -1
                    visibleMonth = visibleMonth.minusMonths(1)
                },
                modifier = Modifier.testTag("date-picker-previous-month")
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = stringResource(R.string.month_prev_month))
            }
            Text(
                text = stringResource(R.string.month_header_title, visibleMonth.year, visibleMonth.monthValue),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    transitionDirection = 1
                    visibleMonth = visibleMonth.plusMonths(1)
                },
                modifier = Modifier.testTag("date-picker-next-month")
            ) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = stringResource(R.string.month_next_month))
            }
        }
        val weekdayLabels = stringArrayResource(R.array.picker_weekday_labels)
        Row(Modifier.fillMaxWidth()) {
            weekdayLabels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp)
                )
            }
        }
        AnimatedContent(
            targetState = visibleMonth,
            transitionSpec = {
                (slideInHorizontally(Motion.interactive()) {
                    transitionDirection * it / 4
                } + fadeIn(Motion.eased(Motion.DURATION_SHORT))) togetherWith
                    (slideOutHorizontally(Motion.interactive()) {
                        -transitionDirection * it / 4
                    } + fadeOut(Motion.exitEased(110)))
            },
            label = "calendarMonth"
        ) { month ->
            CalendarMonthGrid(month, selectedDate) { selectedDate = it }
        }
        YearQuickStrip(
            initialYear = initialDate.year,
            visibleYear = visibleMonth.year,
            onSelectYear = { year ->
                if (year != visibleMonth.year) {
                    transitionDirection = if (year > visibleMonth.year) 1 else -1
                    visibleMonth = YearMonth.of(year, visibleMonth.monthValue)
                }
            }
        )
        PickerActions(confirmLabel, cancelLabel, onDismiss = { requestDismiss(onDismiss) }) {
            val picked = selectedDate
            requestDismiss {
                onConfirm(picked)
                onDismiss()
            }
        }
    }
}

/**
 * 年份快速选择条：横向滚动点选年份，免去连续点"上/下个月"跨年。
 * 范围以选择器打开时的年份为中心 ±20 年，并跟随可见月份自动居中。
 */
@Composable
private fun YearQuickStrip(
    initialYear: Int,
    visibleYear: Int,
    onSelectYear: (Int) -> Unit
) {
    val years = remember(initialYear) { ((initialYear - 20)..(initialYear + 20)).toList() }
    val yearListState = rememberLazyListState(
        initialFirstVisibleItemIndex = (visibleYear - years.first()).coerceIn(0, years.lastIndex)
    )
    LaunchedEffect(visibleYear) {
        val index = (visibleYear - years.first()).coerceIn(0, years.lastIndex)
        yearListState.animateScrollToItem((index - 2).coerceAtLeast(0))
    }
    LazyRow(
        state = yearListState,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(years, key = { it }) { year ->
            val selected = year == visibleYear
            val source = remember { MutableInteractionSource() }
            val scheme = MaterialTheme.colorScheme
            val fill by animateColorAsState(scheme.primary.copy(alpha = if (selected) 1f else 0f),
                Motion.eased(150), label = "yearFill")
            val foreground by animateColorAsState(if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
                Motion.eased(150), label = "yearText")
            Surface(
                onClick = { onSelectYear(year) },
                interactionSource = source,
                shape = AppShapes.small,
                color = fill,
                contentColor = foreground,
                border = if (selected) null
                else BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.testTag("date-picker-year-$year").heightIn(min = 40.dp).pressScale(source, 0.94f)
            ) {
                Text(
                    text = year.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun CalendarMonthGrid(
    month: YearMonth,
    selectedDate: LocalDate,
    onSelect: (LocalDate) -> Unit
) {
    val leadingEmpty = month.atDay(1).dayOfWeek.value - 1
    val cells = remember(month) {
        List(42) { index ->
            val day = index - leadingEmpty + 1
            day.takeIf { it in 1..month.lengthOfMonth() }
        }
    }
    Column(Modifier.fillMaxWidth()) {
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    Box(
                        modifier = Modifier.weight(1f).heightIn(min = 44.dp).aspectRatio(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        if (day != null) {
                            CalendarDayCell(
                                day = day,
                                date = month.atDay(day),
                                selected = month.atDay(day) == selectedDate,
                                onSelect = onSelect
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    day: Int,
    date: LocalDate,
    selected: Boolean,
    onSelect: (LocalDate) -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val progressState = animateFloatAsState(
        if (selected) 1f else 0f,
        Motion.snappy(),
        label = "daySelect"
    )
    // 背景与数字共享颜色进度，仅在绘制阶段读取，缩放仍使用独立弹簧。
    val colorProgress = animateFloatAsState(
        if (selected) 1f else 0f, Motion.eased(150), label = "dayColor"
    )
    Surface(
        onClick = { onSelect(date) },
        interactionSource = source,
        shape = CircleShape,
        color = Color.Transparent,
        modifier = Modifier.size(44.dp).testTag("date-picker-day-$date").pressScale(source, 0.90f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Spacer(
                Modifier.matchParentSize()
                    .graphicsLayer {
                        val scale = 0.84f + 0.16f * progressState.value
                        scaleX = scale
                        scaleY = scale
                    }
                    .drawBehind {
                        val p = colorProgress.value
                        if (p > 0f) {
                            drawCircle(color = scheme.primary.copy(alpha = p))
                        }
                    }
            )
            BasicText(
                day.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = { lerp(scheme.onSurface, scheme.onPrimary, colorProgress.value) }
            )
        }
    }
}

/** 应用自己的 24 小时双滚轮；滚动可打断，松手后吸附到最近数字。 */
@Composable
fun AppTimePickerSheet(
    initialHour: Int,
    initialMinute: Int,
    title: String,
    confirmLabel: String,
    cancelLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    var hour by remember(initialHour) { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var minute by remember(initialMinute) { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }

    AppPickerSheet(tag = "period-time-picker-sheet", onDismiss = onDismiss) { requestDismiss ->
        PickerTitle(title)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NumberWheel(
                values = HourValues,
                initialValue = hour,
                suffix = stringResource(R.string.picker_hour_suffix),
                onValueChange = { hour = it },
                modifier = Modifier.weight(1f).testTag("time-picker-hour-wheel")
            )
            Text(":", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            NumberWheel(
                values = MinuteValues,
                initialValue = minute,
                suffix = stringResource(R.string.picker_minute_suffix),
                onValueChange = { minute = it },
                modifier = Modifier.weight(1f).testTag("time-picker-minute-wheel")
            )
        }
        PickerActions(confirmLabel, cancelLabel, onDismiss = { requestDismiss(onDismiss) }) {
            val pickedHour = hour
            val pickedMinute = minute
            requestDismiss {
                onConfirm(pickedHour, pickedMinute)
                onDismiss()
            }
        }
    }
}

@Composable
private fun NumberWheel(
    values: List<Int>,
    initialValue: Int,
    suffix: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    // 语义描述在 @Composable 上下文里取好，semantics {} 里不能调用 stringResource。
    val wheelContentDescription = stringResource(R.string.picker_wheel_content_description, suffix)
    val initialIndex = values.indexOf(initialValue).coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val itemHeightPx = with(LocalDensity.current) { AppSizes.compactControl.roundToPx().toFloat() }

    val report by rememberUpdatedState(onValueChange)
    LaunchedEffect(listState, values) {
        snapshotFlow {
            if (listState.isScrollInProgress) null else values.getOrNull(listState.firstVisibleItemIndex)
        }.filterNotNull().collect { report(it) }
    }

    Box(
        modifier = modifier
            .height(220.dp)
            .clip(AppShapes.medium)
            .background(MaterialTheme.colorScheme.surface)
            .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, AppShapes.medium)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
            shape = AppShapes.input,
            modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = AppSpacing.sm).height(AppSizes.compactControl)
        ) {}
        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = 88.dp),
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = wheelContentDescription
                    val current = values.getOrNull(listState.firstVisibleItemIndex) ?: initialValue
                    stateDescription = "%02d  %s".format(current, suffix)
                }
        ) {
            itemsIndexed(values, key = { _, value -> value }) { index, value ->
                val centered by remember(listState, index, itemHeightPx) {
                    derivedStateOf {
                        abs(index - listState.firstVisibleItemIndex - listState.firstVisibleItemScrollOffset / itemHeightPx) < 0.5f
                    }
                }
                val foreground by animateColorAsState(if (centered) MaterialTheme.colorScheme.primary else
                    MaterialTheme.colorScheme.onSurfaceVariant, Motion.eased(120), label = "wheelText")
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(AppSizes.compactControl)
                        .graphicsLayer {
                            val distance = abs(index - listState.firstVisibleItemIndex - listState.firstVisibleItemScrollOffset / itemHeightPx)
                            val fraction = (distance / 2f).coerceIn(0f, 1f)
                            alpha = 1f - 0.62f * fraction
                            scaleX = 1.04f - 0.14f * fraction
                            scaleY = scaleX
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "%02d  %s".format(value, suffix),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = foreground,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun AppPickerSheet(
    tag: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(requestDismiss: (() -> Unit) -> Unit) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val requestDismiss = rememberSheetDismiss(sheetState)
    ModalBottomSheet(
        onDismissRequest = { requestDismiss(onDismiss) },
        sheetState = sheetState,
        shape = AppShapes.sheet,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.25f),
        modifier = Modifier.testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.screenH)
                .padding(bottom = AppSpacing.xl),
            content = { content(requestDismiss) }
        )
    }
}

@Composable
private fun PickerTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().padding(bottom = AppSpacing.sm)
    )
}

@Composable
private fun PickerActions(
    confirmLabel: String,
    cancelLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    Spacer(Modifier.height(AppSpacing.md))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm, Alignment.End),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onDismiss) { Text(cancelLabel) }
        Button(onClick = onConfirm, shape = AppShapes.small) { Text(confirmLabel) }
    }
}
