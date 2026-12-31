package com.jaysay.coursetable.ui.screen
import com.jaysay.coursetable.ui.components.AppDropdownMenu
import com.jaysay.coursetable.ui.components.AppTextButton as TextButton
import androidx.compose.material3.IconButton

import androidx.activity.compose.BackHandler
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.TransformOrigin
import com.jaysay.coursetable.ui.theme.pressScale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CalendarViewDay
import androidx.compose.material.icons.rounded.CalendarViewMonth
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.School
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material3.Button
import com.jaysay.coursetable.ui.components.AppDropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.model.AcademicCalendarDayStatus
import com.jaysay.coursetable.data.model.AcademicCalendarStatusResolver
import com.jaysay.coursetable.data.model.AcademicCalendarWeekStatus
import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.model.CourseSearch
import com.jaysay.coursetable.data.model.ScheduleDateException
import com.jaysay.coursetable.data.model.ScheduleDateResolver
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.data.model.TodayAgendaCalculator
import com.jaysay.coursetable.data.preferences.AppPreferences
import com.jaysay.coursetable.data.preferences.PeriodTime
import com.jaysay.coursetable.ui.components.ReadOnlyRecoveryBanner
import com.jaysay.coursetable.ui.components.ScheduleOverviewBar
import com.jaysay.coursetable.ui.components.CustomBackgroundImage
import com.jaysay.coursetable.ui.theme.Motion
import com.jaysay.coursetable.ui.theme.buildResolvedCourseColorMap
import com.jaysay.coursetable.util.LocalTodayState
import com.jaysay.coursetable.util.TimeUtils
import com.jaysay.coursetable.util.rememberSharedToday
import com.jaysay.coursetable.util.rememberToday
import com.jaysay.coursetable.previewWeek
import com.jaysay.coursetable.timeColumnWidth
import kotlin.math.max
import java.time.LocalDate

private val WEEK_DAYS = (1..7).toList()
private val WORK_WEEK_DAYS = (1..5).toList()
private val SINGLE_DAY_LISTS = Array(7) { listOf(it + 1) }

private enum class ScheduleContentKind { WEEK_GRID, DAY, MONTH }

/** 仅在退出动画期间读取上一次已显示的内容，避免先换成下一状态的文案或空网格。 */
@Composable
private fun <T> rememberVisibleValue(value: T, visible: Boolean): T {
    var lastVisible by remember { mutableStateOf(value) }
    if (!visible) return lastVisible
    SideEffect { lastVisible = value }
    return value
}

private fun ScheduleViewMode.contentKind(): ScheduleContentKind = when (this) {
    ScheduleViewMode.WEEK, ScheduleViewMode.WORK_WEEK -> ScheduleContentKind.WEEK_GRID
    ScheduleViewMode.DAY -> ScheduleContentKind.DAY
    ScheduleViewMode.MONTH -> ScheduleContentKind.MONTH
}


/**
 * 今日摘要的分钟级订阅只发生在本组件作用域内：
 * 每 30 秒只重组摘要组件，课表网格与课程卡片不随分钟刷新重组。
 */
/** 视图模式对应的切换按钮图标：月视图用整月日历图标，其余沿用原图标。 */
internal fun viewModeIcon(mode: ScheduleViewMode) = when (mode) {
    ScheduleViewMode.DAY -> Icons.Rounded.CalendarViewDay
    ScheduleViewMode.MONTH -> Icons.Rounded.CalendarViewMonth
    ScheduleViewMode.WORK_WEEK -> WorkWeekIcon
    ScheduleViewMode.WEEK -> Icons.Rounded.ViewWeek
}

@Composable
private fun WeekRow(
    preview: WeekPreview?,
    previewVisible: Boolean,
    modifier: Modifier = Modifier,
    secondary: @Composable WeekPreview.() -> Unit,
    primary: @Composable () -> Unit
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        Box(Modifier.weight(1f)) { primary() }
        if (preview != null) {
            val pane = Modifier.weight(1f)
            val measureOnly = if (previewVisible) pane else pane.clearAndSetSemantics {}.layout { measurable, constraints ->
                val content = measurable.measure(constraints)
                layout(content.width, content.height) {}
            }
            Box(measureOnly) { preview.secondary() }
        }
    }
}

@Composable
private fun rememberTodayAgenda(
    courses: List<Course>,
    periodTimes: List<PeriodTime>,
    semesterStart: String,
    totalWeeks: Int,
    excludedWeekSet: Set<Int>,
    dateExceptions: List<ScheduleDateException>,
    today: LocalDate
) = run {
    val currentMinute = rememberSharedCurrentMinute().value
    remember(courses, periodTimes, semesterStart, totalWeeks, today, currentMinute, excludedWeekSet, dateExceptions) {
        TodayAgendaCalculator.calculate(
            courses = courses,
            periods = periodTimes,
            semesterStart = semesterStart,
            totalWeeks = totalWeeks,
            date = today,
            minuteOfDay = currentMinute,
            excludedWeeks = excludedWeekSet,
            exceptions = dateExceptions
        )
    }
}

@Composable
private fun TodayOverviewSection(
    tableName: String,
    courses: List<Course>,
    periodTimes: List<PeriodTime>,
    semesterStart: String,
    totalWeeks: Int,
    excludedWeekSet: Set<Int>,
    dateExceptions: List<ScheduleDateException>,
    today: LocalDate,
    awayFromToday: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onTableMenuClick: () -> Unit,
    onAddCourseClick: () -> Unit,
    onImportClick: () -> Unit,
    onLocateToday: () -> Unit,
    onAgendaClick: () -> Unit,
    onSettingsClick: () -> Unit,
    writesEnabled: Boolean
) {
    // 分钟订阅与本组件同作用域：每 30 秒只有本节（今日摘要条）随分钟重组，
    // 屏幕顶层不读取分钟状态，课表网格与课程卡片不受影响。
    val agenda = rememberTodayAgenda(courses, periodTimes, semesterStart, totalWeeks, excludedWeekSet, dateExceptions, today)
    ScheduleOverviewBar(
        tableName = tableName,
        agenda = agenda,
        searchQuery = searchQuery,
        onSearchQueryChange = onSearchQueryChange,
        onTableMenuClick = onTableMenuClick,
        onAddCourseClick = onAddCourseClick,
        onImportClick = onImportClick,
        onLocateToday = onLocateToday,
        onAgendaClick = onAgendaClick,
        onSettingsClick = onSettingsClick,
        writesEnabled = writesEnabled,
        awayFromToday = awayFromToday
    )
}

@Composable
fun CourseTableScreen(
    courses: List<Course>,
    currentWeek: Int,
    onImportClick: () -> Unit,
    onCourseClick: (Course) -> Unit,
    onWeekChange: (Int) -> Unit,
    onSettingsClick: () -> Unit = {},
    onCalendarContextClick: () -> Unit = {},
    onAddCourseClick: () -> Unit = {},
    onAddCourseAt: (dayOfWeek: Int, period: Int) -> Unit = { _, _ -> },
    onLocateToday: () -> Unit = {},
    onTableMenuClick: () -> Unit = {},
    tableName: String = "课表1",
    periodTimes: List<PeriodTime> = AppPreferences.defaultPeriods(),
    semesterStart: String = TimeUtils.currentWeekStartDate(),
    totalWeeks: Int = 20,
    excludedWeeks: List<Int> = emptyList(),
    dateExceptions: List<ScheduleDateException> = emptyList(),
    weekLabels: Map<Int, String> = emptyMap(),
    customBackground: ImageBitmap? = null,
    customBackgroundOverlayEnabled: Boolean = true,
    weekCardCompactInfo: Boolean = false,
    hideTimeSlots: Boolean = false,
    viewMode: ScheduleViewMode,
    onViewModeChange: (ScheduleViewMode) -> Unit,
    focusedDay: Int,
    onFocusedDayChange: (Int) -> Unit,
    onAgendaClick: () -> Unit = {},
    readOnlyMessage: String? = null,
    onRecoveryClick: () -> Unit = {},
    parallel: Boolean = false,
    selectedWeek: Int = 0,
    selectedKey: String? = null,
    onWeekCourseClick: (Course, Int) -> Unit = { course, _ -> onCourseClick(course) },
    moveContext: Any = courses,
    onCourseMove: ((course: Course, fromWeek: Int, targetWeek: Int) -> Unit)? = null,
    renderBackground: Boolean = true,
    previewScroll: ScrollState? = null,
    previewVisible: Boolean = true
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val bgColor = MaterialTheme.colorScheme.background
    // 若独立测试/预览调用方未注入共享日期或分钟状态，在这里补齐一次，避免每页重复注册监听/协程。
    val injectedToday = LocalTodayState.current
    val injectedMinute = LocalCurrentMinuteState.current
    val todayState = injectedToday ?: rememberToday()
    val minuteState = injectedMinute ?: rememberCurrentMinute()
    // Keep the pager and model anchored while only the visible week changes during a drag.
    val sourceWeek = currentWeek
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val drag = remember { WeekDrag() }
    drag.sync(readOnlyMessage != null, sourceWeek, totalWeeks) { course, from, target ->
        onCourseMove?.invoke(course, from, target)
    }
    LaunchedEffect(moveContext, sourceWeek, totalWeeks, viewport, viewMode, readOnlyMessage, periodTimes, LocalDensity.current) {
        drag.resetInteraction()
    }
    val currentWeek = drag.week
    val navigationHapticView = LocalView.current
    val weekPagerState = key(totalWeeks) {
        rememberPagerState(initialPage = weekPage(sourceWeek, totalWeeks)) { totalWeeks.coerceAtLeast(1) }
    }
    val weekRequests = remember(weekPagerState, viewMode, courses.isEmpty(), tableName, semesterStart) {
        mutableStateOf(WeekRequests(sourceWeek))
    }
    fun requestWeek(week: Int) {
        weekRequests.value = weekRequests.value.request(week)
    }
    fun navigateWeek(displayedWeek: Int, direction: Int) {
        if (!drag.active && !drag.tracking) {
            val week = (displayedWeek + direction).coerceIn(1, totalWeeks.coerceAtLeast(1))
            requestWeek(week)
            onWeekChange(week)
            return
        }
        val previous = drag.week
        drag.stepWeek(direction)
        if (drag.week != previous) {
            navigationHapticView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    // 生命周期感知的“今天”：跨午夜、回到前台或时区变化后自动校准今日相关展示
    val today = todayState.value
    val todayWeek = remember(semesterStart, totalWeeks, today) {
        TodayAgendaCalculator.semesterWeek(semesterStart, totalWeeks, today) ?: -1
    }
    val todayDow = today.dayOfWeek.value
    val excludedWeekSet = remember(excludedWeeks) { excludedWeeks.toSet() }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    // 月视图锚点：epoch 天数，0 表示未初始化（首次进入月视图时按当前周所在月份重建）。
    // 锚点由落定回写持续同步：切换视图、进出详情不再重置，月视图保持用户上次所在月份；
    // 仅在学期起点/总周数真正变化（换表、改学期设置）时重建，避免跨表沿用失效月份。
    // 用"上一次键值"比较而不是 LaunchedEffect：后者在屏幕重回组合时会重新执行，误清锚点。
    var monthAnchorEpoch by rememberSaveable { androidx.compose.runtime.mutableLongStateOf(0L) }
    val monthSemesterKey = semesterStart to totalWeeks
    var lastMonthSemesterKey by remember { mutableStateOf<Pair<String, Int>?>(null) }
    if (lastMonthSemesterKey != null && lastMonthSemesterKey != monthSemesterKey) {
        monthAnchorEpoch = 0L
    }
    lastMonthSemesterKey = monthSemesterKey
    // 日视图来源：从月视图点日期进入时，系统返回手势应切回月视图（回到原月份）；
    // 从视图菜单或表头点击进入日视图时，返回行为保持原样。
    var dayOpenedFromMonth by rememberSaveable { mutableStateOf(false) }
    // 日视图重新实现：Pager 页码是日期唯一真源。顶部、星期条、课程内容直接读取
    // 同一个 controller；定位/日期点击只是命令，不再额外保存预览与落定两套日期。
    // 注意：控制器本身常驻（保证切换视图后日视图位置不丢），但它的副作用
    // 只在 DAY 分支内激活——周次/星期回写绝不能在周/月视图下运行，
    // 否则屏幕重回组合（详情返回）时会把共享周次拉回日视图旧值造成乱跳。
    val dayController = rememberDayViewController(
        semesterStart = semesterStart,
        totalWeeks = totalWeeks,
        currentWeek = currentWeek,
        focusedDay = focusedDay
    )
    val fallbackDayDate = remember(semesterStart, totalWeeks, currentWeek, focusedDay, today) {
        val start = TimeUtils.semesterWeekStartOrNull(semesterStart)
        start?.plusDays(((currentWeek.coerceAtLeast(1) - 1) * 7L) + focusedDay.coerceIn(1, 7) - 1L)
            ?: today
    }
    fun requestDayDate(date: LocalDate) {
        dayController?.navigateTo(date)
    }
    val filteredExceptions = remember(dateExceptions, searchQuery) {
        if (searchQuery.isBlank()) dateExceptions
        else dateExceptions.filter { it.makeupCourse?.let { course -> CourseSearch.matches(course, searchQuery) } != false }
    }
    val rawExceptionsByDate = remember(dateExceptions) { dateExceptions.groupBy(ScheduleDateException::date) }
    val displayedCourses = remember(courses, searchQuery) { CourseSearch.filter(courses, searchQuery) }
    val preparedSchedule = remember(displayedCourses, semesterStart, totalWeeks, excludedWeekSet, filteredExceptions) {
        ScheduleDateResolver.prepare(displayedCourses, semesterStart, totalWeeks, excludedWeekSet, filteredExceptions)
    }
    val semesterStartDate = preparedSchedule.startDate

    fun visibleDaysFor(mode: ScheduleViewMode) = when (mode) {
        ScheduleViewMode.WORK_WEEK -> WORK_WEEK_DAYS
        ScheduleViewMode.DAY -> SINGLE_DAY_LISTS[focusedDay.coerceIn(1, 7) - 1]
        ScheduleViewMode.WEEK, ScheduleViewMode.MONTH -> WEEK_DAYS
    }
    fun timeWidthFor(mode: ScheduleViewMode) = timeColumnWidth(mode, hideTimeSlots).dp
    fun cellHeightFor(mode: ScheduleViewMode) = when (mode) {
        ScheduleViewMode.WEEK -> 106.dp
        ScheduleViewMode.WORK_WEEK -> 116.dp
        ScheduleViewMode.DAY -> 100.dp
        ScheduleViewMode.MONTH -> 106.dp
    }
    val colorMap = remember(courses, dark) { buildResolvedCourseColorMap(courses, dark) }
    val firstMonthStart = semesterStartDate?.withDayOfMonth(1)
    val lastMonthStart = semesterStartDate?.plusDays(totalWeeks * 7L - 1L)?.withDayOfMonth(1)
    fun monthIndexOf(date: LocalDate): Int =
        if (firstMonthStart == null) 0
        else ((date.year - firstMonthStart.year) * 12 + (date.monthValue - firstMonthStart.monthValue)).coerceAtLeast(0)
    val monthAnchorDate = if (monthAnchorEpoch != 0L) {
        LocalDate.ofEpochDay(monthAnchorEpoch).withDayOfMonth(1)
    } else {
        (semesterStartDate?.plusDays((currentWeek - 1L).coerceAtLeast(0) * 7) ?: today).withDayOfMonth(1)
    }
    val monthAnchorIndex = monthIndexOf(monthAnchorDate)
    val monthCount = if (firstMonthStart == null || lastMonthStart == null) 1 else (monthIndexOf(lastMonthStart) + 1).coerceAtLeast(1)
    fun monthOf(index: Int): LocalDate = firstMonthStart?.plusMonths(index.toLong()) ?: monthAnchorDate
    val monthPagerState = key(firstMonthStart, monthCount) {
        rememberPagerState(initialPage = monthAnchorIndex.coerceIn(0, monthCount - 1)) { monthCount }
    }
    var monthRequestSerial by remember { mutableIntStateOf(0) }
    fun navigateToMonth(index: Int) {
        val clamped = index.coerceIn(0, monthCount - 1)
        monthAnchorEpoch = monthOf(clamped).toEpochDay()
        monthRequestSerial++
    }
    val weekControlTint = MaterialTheme.colorScheme.primary
    val weekDisabledTint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.38f else 0.3f)

    CompositionLocalProvider(
        LocalContentColor provides MaterialTheme.colorScheme.onBackground,
        LocalTodayState provides todayState,
        LocalCurrentMinuteState provides minuteState
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (renderBackground) bgColor else Color.Transparent)
        ) {
            if (renderBackground && customBackground != null) {
                CustomBackgroundImage(customBackground)
                if (customBackgroundOverlayEnabled) {
                    Box(
                        Modifier.fillMaxSize().background(
                            if (dark) Color.Black.copy(alpha = 0.48f)
                            else Color.White.copy(alpha = 0.42f)
                        )
                    )
                }
            }
            Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                // Freeform windows expose captionBar rather than statusBars. Use the
                // complete drawing-safe region, including cutouts and side navigation.
                // Keep wallpaper outside this padding so it still fills the window.
                // 双栏搜索时把键盘余量放到两侧可滚动内容尾部，避免键盘挤掉日期栏和网格。
                .windowInsetsPadding(
                    if (previewScroll == null) WindowInsets.safeDrawing
                    else WindowInsets.systemBars.union(WindowInsets.displayCutout)
                )
                .onSizeChanged { viewport = it }.testTag("course-table-screen")
        ) {
        val next = previewScroll?.let { previewWeek(currentWeek, totalWeeks) }
        val preview = remember(next, viewMode, displayedCourses, semesterStart, totalWeeks, excludedWeekSet, filteredExceptions, weekLabels) {
            next?.let {
                WeekPreview(it, visibleDaysFor(viewMode), displayedCourses, semesterStart, totalWeeks,
                    excludedWeekSet, filteredExceptions, weekLabels)
            }
        }
        val densityForWidth = LocalDensity.current
        val gridContainerWidth = remember(viewport.width, preview != null, densityForWidth) {
            if (viewport.width <= 0) null
            else with(densityForWidth) {
                if (preview != null) ((viewport.width.toDp() - 1.dp) / 2f) else viewport.width.toDp()
            }
        }
        ScheduleTopChrome(
            tableName = tableName,
            courses = courses,
            periodTimes = periodTimes,
            semesterStart = semesterStart,
            semesterStartDate = semesterStartDate,
            totalWeeks = totalWeeks,
            sourceWeek = sourceWeek,
            weekPagerState = weekPagerState,
            weekRequests = weekRequests,
            onWeekSettled = onWeekChange,
            today = today,
            todayWeek = todayWeek,
            todayDow = todayDow,
            focusedDay = focusedDay,
            excludedWeekSet = excludedWeekSet,
            dateExceptions = dateExceptions,
            rawExceptionsByDate = rawExceptionsByDate,
            weekLabels = weekLabels,
            preparedSchedule = preparedSchedule,
            viewMode = viewMode,
            dark = dark,
            dayOpenedFromMonth = dayOpenedFromMonth,
            dayController = dayController,
            fallbackDayDate = fallbackDayDate,
            firstMonthStart = firstMonthStart,
            monthAnchorDate = monthAnchorDate,
            monthAnchorIndex = monthAnchorIndex,
            monthCount = monthCount,
            monthPagerState = monthPagerState,
            monthRequestSerial = monthRequestSerial,
            onMonthSettled = { serial, page ->
                if (serial == monthRequestSerial) monthAnchorEpoch = monthOf(page).toEpochDay()
            },
            onNavigateToMonth = ::navigateToMonth,
            onRequestDayDate = ::requestDayDate,
            onNavigateWeek = ::navigateWeek,
            searchQuery = searchQuery,
            onSearchQueryChange = { searchQuery = it },
            onTableMenuClick = onTableMenuClick,
            onAddCourseClick = onAddCourseClick,
            onImportClick = onImportClick,
            onLocateToday = locate@{
                when (viewMode) {
                    ScheduleViewMode.MONTH -> navigateToMonth(monthIndexOf(today.withDayOfMonth(1)))
                    ScheduleViewMode.DAY -> requestDayDate(today)
                    ScheduleViewMode.WEEK, ScheduleViewMode.WORK_WEEK -> {
                        if (drag.active || drag.tracking) return@locate
                        requestWeek(TimeUtils.semesterWeekOf(semesterStart, today)?.coerceIn(1, totalWeeks.coerceAtLeast(1)) ?: 1)
                    }
                }
                onLocateToday()
            },
            onAgendaClick = onAgendaClick,
            onSettingsClick = onSettingsClick,
            onCalendarContextClick = onCalendarContextClick,
            onViewModeChange = onViewModeChange,
            onFocusedDayChange = onFocusedDayChange,
            onDayOpenedFromMonthChange = { dayOpenedFromMonth = it },
            onBackFromDayToMonth = { date ->
                monthAnchorEpoch = date.withDayOfMonth(1).toEpochDay()
                onViewModeChange(ScheduleViewMode.MONTH)
            },
            readOnlyMessage = readOnlyMessage,
            onRecoveryClick = onRecoveryClick,
            preview = preview,
            previewVisible = previewVisible,
            drag = drag,
            navigationHapticView = navigationHapticView,
            visibleDaysFor = ::visibleDaysFor,
            timeWidthFor = ::timeWidthFor,
            weekControlTint = weekControlTint,
            weekDisabledTint = weekDisabledTint
        )

        if (courses.isEmpty()) {
            EmptySchedule(
                onImportClick = if (readOnlyMessage == null) onImportClick else ({}),
                onAddCourseClick = if (readOnlyMessage == null) onAddCourseClick else ({}),
                readOnly = readOnlyMessage != null
            )
        } else {
            val weekScroll = rememberSaveable(
                viewMode == ScheduleViewMode.WEEK || viewMode == ScheduleViewMode.WORK_WEEK,
                saver = ScrollState.Saver
            ) { ScrollState(0) }
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().then(drag.run { Modifier.dragInput() })) {
            WeekRow(preview, previewVisible, Modifier.fillMaxSize(), secondary = {
                if (!previewVisible) return@WeekRow
                val activeWeek = this.week
                AnimatedContent(
                    targetState = this,
                    contentKey = { it.week },
                    transitionSpec = {
                        val sign = if (targetState.week > initialState.week) 1 else -1
                        (slideInHorizontally(tween(170)) { sign * it / 8 } + fadeIn(tween(170))) togetherWith
                            (slideOutHorizontally(tween(170)) { -sign * it / 8 } + fadeOut(tween(170)))
                    },
                    label = "previewWeek"
                ) { displayed ->
                    val active = displayed.week == activeWeek
                    val scroll = if (active) requireNotNull(previewScroll) else rememberScrollState(previewScroll?.value ?: 0)
                    Column(Modifier.fillMaxSize()
                        .then(if (active) Modifier.testTag("preview-scroll") else Modifier)
                        .verticalScroll(scroll, enabled = active && !drag.active && !drag.armed).imePadding()) {
                        TableGrid(
                            displayed.entries, colorMap, displayed.days, timeWidthFor(viewMode), cellHeightFor(viewMode), displayed.week,
                            onCourseClick = { if (active) onWeekCourseClick(it, displayed.week) }, onEmptyCellClick = { _, _ -> },
                            periodTimes = periodTimes, dark = dark, todayWeek = todayWeek, todayDow = todayDow,
                            viewMode = viewMode, hasCustomBackground = customBackground != null,
                            weekCardCompactInfo = weekCardCompactInfo, hideTimeSlots = hideTimeSlots,
                            useHero = false, preview = true,
                            drag = drag.takeUnless { !active || (displayed.status.suspended && displayed.status.makeupCount == 0) },
                            containerWidth = gridContainerWidth
                        )
                    }
                }
            }) {
                val contentKind = viewMode.contentKind()
                AnimatedContent(
                    targetState = contentKind,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        (fadeIn(Motion.eased(180)) + scaleIn(Motion.interactive(), 0.985f)) togetherWith
                            fadeOut(Motion.exitEased(110))
                    },
                    label = "viewModeContent"
                ) { kind ->
                    val active = kind == contentKind
                    when (kind) {
                        ScheduleContentKind.MONTH -> {
                            // 延迟预热相邻月，确保切入月视图首帧只渲染当前月。
                            var preloadMonths by remember { mutableStateOf(false) }
                            LaunchedEffect(Unit) {
                                withFrameNanos { }
                                delay(220)
                                preloadMonths = true
                            }
                            val monthFling = PagerDefaults.flingBehavior(
                                state = monthPagerState,
                                pagerSnapDistance = PagerSnapDistance.atMost(1),
                                snapAnimationSpec = spring(dampingRatio = 0.88f, stiffness = 560f),
                                decayAnimationSpec = exponentialDecay(frictionMultiplier = 2.2f)
                            )
                            HorizontalPager(
                                state = monthPagerState,
                                flingBehavior = monthFling,
                                modifier = Modifier.fillMaxSize().testTag("month-swipe-area"),
                                beyondViewportPageCount = if (preloadMonths) 1 else 0,
                                key = { page -> monthOf(page).toEpochDay() }
                            ) { page ->
                                val pageMonthStart = monthOf(page)
                                MonthPageSemanticsBox(
                                    isSettledProvider = { page == monthPagerState.settledPage }
                                ) {
                                    MonthGrid(
                                        modifier = Modifier.fillMaxSize(),
                                        preparedSchedule = preparedSchedule,
                                        courses = displayedCourses,
                                        courseColors = colorMap,
                                        monthStart = pageMonthStart,
                                        totalWeeks = totalWeeks,
                                        semesterStart = semesterStart,
                                        excludedWeekSet = excludedWeekSet,
                                        dateExceptions = filteredExceptions,
                                        weekLabels = weekLabels,
                                        dark = dark,
                                        onDayClick = { date ->
                                            dayOpenedFromMonth = true
                                            monthAnchorEpoch = pageMonthStart.toEpochDay()
                                            requestDayDate(date)
                                            onWeekChange(TimeUtils.semesterWeekOrNull(semesterStart, totalWeeks, date) ?: 1)
                                            onFocusedDayChange(date.dayOfWeek.value)
                                            onViewModeChange(ScheduleViewMode.DAY)
                                        }
                                    )
                                }
                            }
                        }
                        ScheduleContentKind.DAY -> {
                            dayController?.let { controller ->
                                if (active) {
                                    DayViewControllerEffects(
                                        controller = controller,
                                        semesterStart = semesterStart,
                                        totalWeeks = totalWeeks,
                                        onWeekChange = onWeekChange,
                                        onFocusedDayChange = onFocusedDayChange
                                    )
                                }
                                DaySchedulePager(
                                    modifier = Modifier.fillMaxSize(),
                                    controller = controller,
                                    displayedCourses = displayedCourses,
                                    colorMap = colorMap,
                                    timeWidth = timeWidthFor(ScheduleViewMode.DAY),
                                    cellHeight = cellHeightFor(ScheduleViewMode.DAY),
                                    totalWeeks = totalWeeks,
                                    onCourseClick = onCourseClick,
                                    onEmptyCellClick = if (readOnlyMessage == null) onAddCourseAt else ({ _, _ -> }),
                                    periodTimes = periodTimes,
                                    dark = dark,
                                    hasCustomBackground = customBackground != null,
                                    weekCardCompactInfo = weekCardCompactInfo,
                                    hideTimeSlots = hideTimeSlots,
                                    semesterStart = semesterStart,
                                    excludedWeekSet = excludedWeekSet,
                                    dateExceptions = filteredExceptions,
                                    preparedSchedule = preparedSchedule,
                                    containerWidth = gridContainerWidth
                                )
                            }
                        }
                        ScheduleContentKind.WEEK_GRID -> {
                            // 退出到日/月视图时，保留原网格的列数，避免五天网格在淡出前跳成七天。
                            val gridMode = rememberVisibleValue(viewMode, active)
                            WeekPagerSection(
                                drag = drag,
                                canMove = onCourseMove != null,
                                parallel = parallel,
                                selectedWeek = selectedWeek,
                                selectedKey = selectedKey,
                                modifier = Modifier.fillMaxSize(),
                                active = active,
                                scrollState = weekScroll,
                                displayedCourses = displayedCourses,
                                preparedSchedule = preparedSchedule,
                                exceptionsByDate = rawExceptionsByDate,
                                colorMap = colorMap,
                                visibleDays = visibleDaysFor(gridMode),
                                timeWidth = timeWidthFor(gridMode),
                                cellHeight = cellHeightFor(gridMode),
                                currentWeek = sourceWeek,
                                totalWeeks = totalWeeks,
                                pagerState = weekPagerState,
                                onCourseClick = onWeekCourseClick,
                                onEmptyCellClick = if (readOnlyMessage == null) onAddCourseAt else ({ _, _ -> }),
                                periodTimes = periodTimes,
                                dark = dark,
                                todayWeek = todayWeek,
                                todayDow = todayDow,
                                viewMode = gridMode,
                                hasCustomBackground = customBackground != null,
                                weekCardCompactInfo = weekCardCompactInfo,
                                hideTimeSlots = hideTimeSlots,
                                searchQuery = searchQuery,
                                onClearSearch = { searchQuery = "" },
                                semesterStart = semesterStart,
                                excludedWeekSet = excludedWeekSet,
                                weekLabels = weekLabels,
                                containerWidth = gridContainerWidth
                            )
                        }
                    }
                }
            }
            drag.Overlay()
            }
        }
            }
        }
    }
}

/** 独立动画作用域：周进度标尺只在 Canvas DrawScope 读取进度值，切周零重组。 */
@Composable
private fun AnimatedWeekProgressRuler(targetProgress: Float, modifier: Modifier = Modifier) {
    val progressState = animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = Motion.interactive(),
        label = "weekProgress"
    )
    WeekProgressRuler(progressProvider = { progressState.value }, modifier = modifier)
}

/**
 * 独立动画作用域：胶囊背景色、边框、按压反馈与视图切换按钮菜单的状态完全收敛于此，
 * 避免切换视图/翻周/按压时带动整个 CourseTableScreen 和课表网格逐帧重组。
 */
@Composable
private fun ScheduleNavigationRow(
    preview: WeekPreview?,
    previewVisible: Boolean,
    navigationHeight: Dp,
    dark: Boolean,
    todayWeek: Int,
    viewMode: ScheduleViewMode,
    periodIndex: Int,
    title: String,
    summary: String,
    isCurrentPeriodHighlighted: Boolean,
    stackedTitle: Boolean,
    prevEnabled: Boolean,
    nextEnabled: Boolean,
    weekControlTint: Color,
    weekDisabledTint: Color,
    onPrevClick: () -> Unit,
    onNextClick: () -> Unit,
    onSelectMode: (ScheduleViewMode) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val capsuleColor by animateColorAsState(
        if (isCurrentPeriodHighlighted) scheme.primaryContainer.copy(alpha = if (dark) 0.92f else 0.88f)
        else scheme.surfaceVariant.copy(alpha = if (dark) 0.76f else 0.62f), Motion.eased(170), label = "capsuleBg")
    val borderColor by animateColorAsState(
        if (isCurrentPeriodHighlighted) scheme.primary.copy(alpha = if (dark) 0.62f else 0.36f)
        else scheme.outlineVariant.copy(alpha = 0.72f), Motion.eased(170), label = "capsuleBorder")
    val borderWidth by animateDpAsState(if (isCurrentPeriodHighlighted) 1.dp else 0.75.dp, Motion.eased(170), label = "capsuleBorderW")
    val titleColor by animateColorAsState(
        if (isCurrentPeriodHighlighted) scheme.onPrimaryContainer else scheme.onSurface, Motion.eased(170), label = "capsuleTitle")
    val summaryColor by animateColorAsState(
        if (isCurrentPeriodHighlighted) scheme.primary else scheme.onSurfaceVariant, Motion.eased(170), label = "capsuleSummary")
    val selectMode by rememberUpdatedState(onSelectMode)
    val previousPress = remember { MutableInteractionSource() }
    val nextPress = remember { MutableInteractionSource() }
    val leftPressed by previousPress.collectIsPressedAsState()
    val rightPressed by nextPress.collectIsPressedAsState()
    val pressDirection = rightPressed.compareTo(leftPressed).toFloat()
    val monthly = viewMode == ScheduleViewMode.MONTH

    WeekRow(preview, previewVisible, secondary = {
        Navigation(navigationHeight, dark, todayWeek, pressDirection)
    }) {
        Row(
            modifier = Modifier.fillMaxWidth().height(navigationHeight).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = NavigationBottomPadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("week-navigation")
                    .semantics { selected = isCurrentPeriodHighlighted }
                    .then(key(monthly) {
                        Modifier.capsuleMotion(periodIndex, isCurrentPeriodHighlighted, pressDirection)
                    }),
                shape = CircleShape,
                color = capsuleColor,
                border = BorderStroke(borderWidth, borderColor)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPrevClick,
                        enabled = prevEnabled,
                        interactionSource = previousPress,
                        modifier = Modifier.size(46.dp).pressScale(previousPress, 0.94f)
                    ) {
                        Icon(
                            Icons.Rounded.ChevronLeft,
                            stringResource(if (monthly) R.string.month_prev_month else R.string.course_prev_week),
                            tint = if (prevEnabled) weekControlTint else weekDisabledTint,
                            modifier = Modifier.size(27.dp)
                        )
                    }
                    PeriodTitle(
                        Modifier.weight(1f).fillMaxHeight(),
                        viewMode, periodIndex, title, summary,
                        titleColor, summaryColor, stackedTitle
                    )
                    IconButton(
                        onClick = onNextClick,
                        enabled = nextEnabled,
                        interactionSource = nextPress,
                        modifier = Modifier.size(46.dp).pressScale(nextPress, 0.94f)
                    ) {
                        Icon(
                            Icons.Rounded.ChevronRight,
                            stringResource(if (monthly) R.string.month_next_month else R.string.course_next_week),
                            tint = if (nextEnabled) weekControlTint else weekDisabledTint,
                            modifier = Modifier.size(27.dp)
                        )
                    }
                }
            }
            ViewModeMenuButton(
                viewMode = viewMode,
                dark = dark,
                onSelectMode = { selectMode(it) }
            )
        }
    }
}

@Composable
private fun ViewModeMenuButton(
    viewMode: ScheduleViewMode,
    dark: Boolean,
    onSelectMode: (ScheduleViewMode) -> Unit
) {
    var viewMenuExpanded by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Box {
        val viewBtnInteraction = remember { MutableInteractionSource() }
        val modeDescription = stringResource(R.string.course_view_mode_current_desc, viewMode.label)
        val buttonScaleState = animateFloatAsState(if (viewMenuExpanded) 0.94f else 1f, Motion.snappy(), label = "viewBtnScale")
        val rotationState = animateFloatAsState(if (viewMenuExpanded) 15f else 0f, Motion.snappy(), label = "viewBtnRot")
        val buttonColor by animateColorAsState(
            if (viewMenuExpanded) scheme.primary else scheme.primaryContainer.copy(alpha = if (dark) 0.86f else 0.76f),
            Motion.eased(220), label = "viewBtnBg")
        val iconColor by animateColorAsState(
            if (viewMenuExpanded) scheme.onPrimary else scheme.onPrimaryContainer, Motion.eased(220), label = "viewBtnIcon")
        val buttonBorder by animateColorAsState(
            if (viewMenuExpanded) scheme.primary else scheme.primary.copy(alpha = if (dark) 0.56f else 0.32f),
            Motion.eased(220), label = "viewBtnBorder")
        Surface(
            onClick = { viewMenuExpanded = true },
            interactionSource = viewBtnInteraction,
            modifier = Modifier.fillMaxHeight().aspectRatio(1f)
                .pressScale(viewBtnInteraction, 0.94f)
                .graphicsLayer { scaleX = buttonScaleState.value; scaleY = buttonScaleState.value }
                .testTag("view-mode-button").semantics { contentDescription = modeDescription },
            shape = CircleShape,
            color = buttonColor,
            border = BorderStroke(0.9.dp, buttonBorder)
        ) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedContent(viewMode, transitionSpec = {
                    (scaleIn(Motion.snappy(), 0.8f) + fadeIn(Motion.eased(160))) togetherWith
                        (scaleOut(Motion.exitEased(110), 0.8f) + fadeOut(Motion.exitEased(110)))
                }, label = "modeIcon") { mode ->
                    Icon(viewModeIcon(mode), null, tint = iconColor,
                        modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = rotationState.value })
                }
            }
        }
        AppDropdownMenu(
            expanded = viewMenuExpanded,
            transformOrigin = TransformOrigin(0.85f, 0f),
            initialScale = 0.76f,
            rise = 8.dp,
            onDismissRequest = { viewMenuExpanded = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(
                0.75.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
            )
        ) {
            ScheduleViewMode.entries.forEach { mode ->
                AppDropdownMenuItem(
                    modifier = Modifier.testTag("view-mode-${mode.name.lowercase()}"),
                    text = {
                        Text(
                            stringResource(R.string.course_view_mode_label, mode.label),
                            color = if (mode == viewMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (mode == viewMode) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    leadingIcon = {
                        Icon(
                            viewModeIcon(mode),
                            null,
                            tint = if (mode == viewMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    onClick = {
                        viewMenuExpanded = false
                        onSelectMode(mode)
                    }
                )
            }
        }
    }
}

/**
 * 周次翻页：HorizontalPager 提供跟手滑动、边缘回弹与翻页联动；
 * 纵向滚动状态独立于周次，翻页时保持阅读位置。
 */
@Composable
private fun WeekPagerSection(
    drag: WeekDrag,
    canMove: Boolean,
    parallel: Boolean,
    selectedWeek: Int,
    selectedKey: String?,
    active: Boolean,
    scrollState: ScrollState,
    modifier: Modifier,
    displayedCourses: List<Course>,
    preparedSchedule: ScheduleDateResolver.Prepared,
    exceptionsByDate: Map<String, List<ScheduleDateException>>,
    colorMap: Map<String, Color>,
    visibleDays: List<Int>,
    timeWidth: Dp,
    cellHeight: Dp,
    currentWeek: Int,
    totalWeeks: Int,
    pagerState: PagerState,
    onCourseClick: (Course, Int) -> Unit,
    onEmptyCellClick: (Int, Int) -> Unit,
    periodTimes: List<PeriodTime>,
    dark: Boolean,
    todayWeek: Int,
    todayDow: Int,
    viewMode: ScheduleViewMode,
    hasCustomBackground: Boolean,
    weekCardCompactInfo: Boolean,
    hideTimeSlots: Boolean,
    searchQuery: String,
    onClearSearch: () -> Unit,
    semesterStart: String,
    excludedWeekSet: Set<Int>,
    weekLabels: Map<Int, String>,
    containerWidth: Dp?
) {

    // 仅在真正按下长按时检查是否处于滑动中，不在 TableGrid 组合参数中读取 isScrollInProgress/settledPage，
    // 彻底消除翻页起手/落稳瞬间把 drag 置空导致的整页 500 节点拆装重组。
    DisposableEffect(drag, pagerState) {
        drag.canStartDrag = {
            !pagerState.isScrollInProgress && pagerState.currentPage == pagerState.settledPage
        }
        onDispose { drag.canStartDrag = { true } }
    }

    // 延迟预热相邻周：切入周视图首帧只构建当前周，空闲后预先铺好左右周，滑动即时跟手。
    var preloadNeighbors by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(220)
        preloadNeighbors = true
    }

    // 五天和七天复用同一 Pager。首次进入、从日/月返回都由外层转场负责。
    var previousMode by remember { mutableStateOf<ScheduleViewMode?>(null) }
    val gridScale = remember { Animatable(1f) }
    val gridAlpha = remember { Animatable(1f) }
    LaunchedEffect(active, viewMode) {
        val previous = previousMode
        previousMode = viewMode.takeIf { active }
        if (active && previous != null && previous != viewMode) {
            gridScale.snapTo(0.985f)
            gridAlpha.snapTo(0.25f)
            launch { gridScale.animateTo(1f, Motion.interactive()) }
            gridAlpha.animateTo(1f, Motion.eased(180))
        } else if (!active) {
            gridScale.snapTo(1f)
            gridAlpha.snapTo(1f)
        }
    }

    val dragging = drag.active
    HorizontalPager(
        state = pagerState,
        userScrollEnabled = !dragging && !drag.armed,
        flingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            pagerSnapDistance = PagerSnapDistance.atMost(1),
            snapAnimationSpec = spring(dampingRatio = 0.88f, stiffness = 560f),
            decayAnimationSpec = exponentialDecay(frictionMultiplier = 2.2f)
        ),
        modifier = modifier.testTag("week-swipe-area").graphicsLayer {
            scaleX = gridScale.value
            scaleY = scaleX
            alpha = gridAlpha.value
        },
        key = { it + 1 },
        beyondViewportPageCount = if (preloadNeighbors) 1 else 0
    ) { pageIndex ->
        val isDragHostPage = dragging && pageIndex + 1 == currentWeek
        val renderPage: @Composable (Int) -> Unit = { displayedWeek ->
            val displayedStatus = remember(
                displayedWeek, preparedSchedule.startDate, totalWeeks, excludedWeekSet, exceptionsByDate, weekLabels
            ) {
                AcademicCalendarStatusResolver.week(
                    displayedWeek, preparedSchedule.startDate, totalWeeks, excludedWeekSet, exceptionsByDate, weekLabels
                )
            }
            val resolvedCourses = remember(
                visibleDays, preparedSchedule, displayedWeek, semesterStart, searchQuery
            ) {
                resolveWeekEntries(visibleDays, preparedSchedule, displayedWeek, semesterStart, searchQuery)
            }
            val content = when {
                displayedStatus.suspended && displayedStatus.makeupCount == 0 -> WeekContent.SUSPENDED
                displayedCourses.isEmpty() && resolvedCourses.isEmpty() -> WeekContent.NO_RESULTS
                else -> WeekContent.GRID
            }
            AnimatedContent(
                targetState = content,
                transitionSpec = { fadeIn(Motion.eased(160)) togetherWith fadeOut(Motion.exitEased(100)) },
                label = "weekContent"
            ) { state ->
                val showing = state == content
                when (state) {
                    WeekContent.SUSPENDED -> {
                        val label = rememberVisibleValue(displayedStatus.label, showing)
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp).testTag("suspended-week-content"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Rounded.EventBusy,
                                null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(38.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                label ?: stringResource(
                                    R.string.course_week_suspended, displayedWeek
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    WeekContent.NO_RESULTS -> {
                        val query = rememberVisibleValue(searchQuery, showing)
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                stringResource(R.string.course_search_no_match, query),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = onClearSearch) {
                                Text(stringResource(R.string.course_search_clear))
                            }
                        }
                    }
                    WeekContent.GRID -> {
                        val entries = rememberVisibleValue(resolvedCourses, showing)
                        Column(
                            modifier = Modifier.fillMaxSize().verticalScroll(scrollState, enabled = !dragging && !drag.armed)
                                .imePadding()
                                .semantics {
                                    testTag = if (pageIndex == pagerState.settledPage) "schedule-scroll"
                                    else "schedule-scroll-$displayedWeek"
                                }
                        ) {
                            TableGrid(
                                courses = entries,
                                drag = drag.takeIf {
                                    showing && active && canMove && pageIndex + 1 == currentWeek &&
                                        (!dragging || displayedWeek == drag.week)
                                },
                                colorMap = colorMap,
                                visibleDays = visibleDays,
                                timeWidth = timeWidth,
                                cellHeight = cellHeight,
                                currentWeek = displayedWeek,
                                onCourseClick = { if (showing) onCourseClick(it, displayedWeek) },
                                selectedKey = selectedKey.takeIf { displayedWeek == selectedWeek },
                                useHero = showing && !parallel,
                                onEmptyCellClick = onEmptyCellClick,
                                periodTimes = periodTimes,
                                dark = dark,
                                todayWeek = todayWeek,
                                todayDow = todayDow,
                                viewMode = viewMode,
                                hasCustomBackground = hasCustomBackground,
                                weekCardCompactInfo = weekCardCompactInfo,
                                hideTimeSlots = hideTimeSlots,
                                containerWidth = containerWidth,
                                emptyCellsEnabled = { showing && pageIndex == pagerState.settledPage }
                            )
                        }
                    }
                }
            }
        }
        // 仅跨周拖拽时叠加方向滑动，普通翻页直接交给 Pager。
        if (isDragHostPage) {
            AnimatedContent(drag.week, transitionSpec = {
                val sign = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(170)) { sign * it / 8 } + fadeIn(tween(170))) togetherWith
                    (slideOutHorizontally(tween(170)) { -sign * it / 8 } + fadeOut(tween(170)))
            }, label = "dragWeek") { displayedWeek ->
                renderPage(displayedWeek)
            }
        } else {
            renderPage(pageIndex + 1)
        }
    }
}

private enum class WeekContent { SUSPENDED, NO_RESULTS, GRID }

/**
 * 隔离月视图翻页时的语义标签与 testTag 读取，避免拖动过中线时带动 MonthGrid 整月重组。
 */
@Composable
private fun MonthPageSemanticsBox(
    isSettledProvider: () -> Boolean,
    content: @Composable () -> Unit
) {
    val isSettled by remember(isSettledProvider) { derivedStateOf { isSettledProvider() } }
    Box(
        modifier = Modifier.fillMaxSize().then(
            if (isSettled) Modifier.testTag("month-grid")
            else Modifier.clearAndSetSemantics { }
        )
    ) {
        content()
    }
}

/**
 * 独立顶栏作用域：收拢周、日、月视图的实时页码订阅，
 * 滑动翻页跨过中线更新标题/星期条/进度条时，下方 HorizontalPager 0 次重组。
 */
@Composable
private fun ScheduleTopChrome(
    tableName: String,
    courses: List<Course>,
    periodTimes: List<PeriodTime>,
    semesterStart: String,
    semesterStartDate: LocalDate?,
    totalWeeks: Int,
    sourceWeek: Int,
    weekPagerState: PagerState,
    weekRequests: MutableState<WeekRequests>,
    onWeekSettled: (Int) -> Unit,
    today: LocalDate,
    todayWeek: Int,
    todayDow: Int,
    focusedDay: Int,
    excludedWeekSet: Set<Int>,
    dateExceptions: List<ScheduleDateException>,
    rawExceptionsByDate: Map<String, List<ScheduleDateException>>,
    weekLabels: Map<Int, String>,
    preparedSchedule: ScheduleDateResolver.Prepared,
    viewMode: ScheduleViewMode,
    dark: Boolean,
    dayOpenedFromMonth: Boolean,
    dayController: DayViewController?,
    fallbackDayDate: LocalDate,
    firstMonthStart: LocalDate?,
    monthAnchorDate: LocalDate,
    monthAnchorIndex: Int,
    monthCount: Int,
    monthPagerState: PagerState,
    monthRequestSerial: Int,
    onMonthSettled: (serial: Int, page: Int) -> Unit,
    onNavigateToMonth: (Int) -> Unit,
    onRequestDayDate: (LocalDate) -> Unit,
    onNavigateWeek: (displayedWeek: Int, direction: Int) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onTableMenuClick: () -> Unit,
    onAddCourseClick: () -> Unit,
    onImportClick: () -> Unit,
    onLocateToday: () -> Unit,
    onAgendaClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onCalendarContextClick: () -> Unit,
    onViewModeChange: (ScheduleViewMode) -> Unit,
    onFocusedDayChange: (Int) -> Unit,
    onDayOpenedFromMonthChange: (Boolean) -> Unit,
    onBackFromDayToMonth: (LocalDate) -> Unit,
    readOnlyMessage: String?,
    onRecoveryClick: () -> Unit,
    preview: WeekPreview?,
    previewVisible: Boolean,
    drag: WeekDrag,
    navigationHapticView: android.view.View,
    visibleDaysFor: (ScheduleViewMode) -> List<Int>,
    timeWidthFor: (ScheduleViewMode) -> Dp,
    weekControlTint: Color,
    weekDisabledTint: Color
) {
    val dayPreviewDate = if (viewMode == ScheduleViewMode.DAY) {
        dayController?.displayDate ?: fallbackDayDate
    } else {
        fallbackDayDate
    }
    val requests = weekRequests.value
    val displayedWeek = when {
        viewMode == ScheduleViewMode.DAY ->
            TimeUtils.semesterWeekOrNull(semesterStart, totalWeeks, dayPreviewDate) ?: sourceWeek
        (viewMode == ScheduleViewMode.WEEK || viewMode == ScheduleViewMode.WORK_WEEK) && courses.isNotEmpty() -> {
            val dragging = drag.active || drag.tracking
            val sync = remember(weekPagerState) { mutableStateOf(WeekPagerSync()) }
            val observed = requests.observe(sourceWeek, sync.value.completedSerial)
            if (observed !== requests) SideEffect {
                // 本帧已经使用新目标，提交观察结果时不能覆盖更新的点击。
                if (weekRequests.value === requests) weekRequests.value = observed
            }
            val target = weekPage(if (dragging) sourceWeek else observed.targetWeek, totalWeeks)
            val serial = observed.serial
            SyncWeekPager(weekPagerState, target, serial, sync) { page ->
                if (weekRequests.value.serial == serial) {
                    weekRequests.value = weekRequests.value.report(page + 1)
                    onWeekSettled(page + 1)
                }
            }
            if (dragging) drag.week else sync.value.displayedPage(target, serial, totalWeeks) {
                weekPagerState.currentPage
            } + 1
        }
        else -> sourceWeek
    }
    val isTodayWeek = todayWeek > 0 && displayedWeek == todayWeek
    val calendarWeek = displayedWeek
    val weekCourseCount = remember(preparedSchedule, calendarWeek, semesterStartDate) {
        if (semesterStartDate == null) 0 else {
            val baseOffset = (calendarWeek - 1L) * 7L
            var count = 0
            for (dayOffset in 0L..6L) {
                count += preparedSchedule.coursesOn(semesterStartDate.plusDays(baseOffset + dayOffset)).size
            }
            count
        }
    }
    val weekStatus = remember(calendarWeek, semesterStartDate, totalWeeks, excludedWeekSet, rawExceptionsByDate, weekLabels) {
        AcademicCalendarStatusResolver.week(
            calendarWeek, semesterStartDate, totalWeeks, excludedWeekSet, rawExceptionsByDate, weekLabels
        )
    }
    val dayStatuses = remember(displayedWeek, semesterStartDate, totalWeeks, excludedWeekSet, rawExceptionsByDate, weekLabels) {
        if (semesterStartDate == null) emptyMap() else (1..7).associateWith { day ->
            val date = semesterStartDate.plusDays((displayedWeek - 1L) * 7L + day - 1L)
            AcademicCalendarStatusResolver.day(
                date, semesterStartDate, totalWeeks, excludedWeekSet, rawExceptionsByDate, weekLabels
            )
        }
    }
    val displayedMonthIndex = if (viewMode == ScheduleViewMode.MONTH && courses.isNotEmpty()) {
        val serial = monthRequestSerial
        rememberSyncedMonthPage(monthPagerState, monthAnchorIndex, serial, monthCount) { page ->
            onMonthSettled(serial, page)
        }
    } else monthAnchorIndex.coerceIn(0, monthCount - 1)
    val displayedMonthDate = firstMonthStart?.plusMonths(displayedMonthIndex.toLong()) ?: monthAnchorDate
    val monthCourseCount = if (viewMode == ScheduleViewMode.MONTH && firstMonthStart != null) {
        remember(preparedSchedule, displayedMonthDate) {
            var count = 0
            val daysInMonth = displayedMonthDate.lengthOfMonth()
            for (offset in 0 until daysInMonth) {
                count += preparedSchedule.coursesOn(displayedMonthDate.plusDays(offset.toLong())).size
            }
            count
        }
    } else 0
    val awayFromToday = when (viewMode) {
        ScheduleViewMode.MONTH -> displayedMonthDate != today.withDayOfMonth(1)
        ScheduleViewMode.DAY -> dayPreviewDate != today
        else -> displayedWeek != todayWeek
    }
    if (viewMode == ScheduleViewMode.DAY && dayOpenedFromMonth) {
        BackHandler {
            onBackFromDayToMonth(dayPreviewDate)
        }
    }

    WeekRow(preview, previewVisible, secondary = { Overview(dark) }) {
        TodayOverviewSection(
            tableName = tableName,
            courses = courses,
            periodTimes = periodTimes,
            semesterStart = semesterStart,
            totalWeeks = totalWeeks,
            excludedWeekSet = excludedWeekSet,
            dateExceptions = dateExceptions,
            today = today,
            awayFromToday = awayFromToday,
            searchQuery = searchQuery,
            onSearchQueryChange = onSearchQueryChange,
            onTableMenuClick = onTableMenuClick,
            onAddCourseClick = onAddCourseClick,
            onImportClick = onImportClick,
            onLocateToday = onLocateToday,
            onAgendaClick = onAgendaClick,
            onSettingsClick = onSettingsClick,
            writesEnabled = readOnlyMessage == null
        )
    }

    readOnlyMessage?.let { message ->
        ReadOnlyRecoveryBanner(message = message, onRecoveryClick = onRecoveryClick)
    }

    if (courses.isNotEmpty()) {
        val navigationDensity = LocalDensity.current
        val largeNavigationText = navigationDensity.fontScale > 1.3f
        val navigationHeight = if (largeNavigationText) with(navigationDensity) {
            18.sp.toDp() * 2 + 13.sp.toDp()
        } + 28.dp else 58.dp
        val isCurrentPeriodHighlighted = if (viewMode == ScheduleViewMode.MONTH) {
            displayedMonthDate == today.withDayOfMonth(1)
        } else isTodayWeek
        val monthly = viewMode == ScheduleViewMode.MONTH
        val periodIndex = if (monthly) displayedMonthIndex else displayedWeek
        val title = if (monthly) stringResource(
            if (largeNavigationText) R.string.month_header_stacked else R.string.month_header_title,
            displayedMonthDate.year, displayedMonthDate.monthValue
        ) else stringResource(R.string.course_week_number, displayedWeek)
        val summary = if (monthly) stringResource(
            if (largeNavigationText) R.string.month_course_count_short else R.string.month_course_count,
            monthCourseCount
        ) else when {
            weekStatus.suspended && weekStatus.label != null -> stringResource(
                R.string.course_week_label_suspended, weekStatus.label
            )
            weekStatus.suspended -> stringResource(R.string.course_calendar_context_suspended)
            weekStatus.label != null -> stringResource(
                R.string.course_week_label_count, weekStatus.label, weekCourseCount
            )
            weekStatus.dateAdjustmentCount > 0 -> stringResource(
                R.string.course_week_adjustment_count,
                weekCourseCount,
                weekStatus.dateAdjustmentCount
            )
            else -> stringResource(R.string.course_week_course_count, weekCourseCount)
        }
        val prevEnabled = when (viewMode) {
            ScheduleViewMode.MONTH -> displayedMonthIndex > 0
            else -> displayedWeek > 1
        }
        val nextEnabled = when (viewMode) {
            ScheduleViewMode.MONTH -> displayedMonthIndex < monthCount - 1
            else -> displayedWeek < totalWeeks
        }
        // 同一帧内再次点击时，上一条命令可能还没显示在胶囊上。
        fun stepWeek(direction: Int) {
            val latest = weekRequests.value
            onNavigateWeek(if (latest.serial == requests.serial) displayedWeek else latest.targetWeek, direction)
        }
        ScheduleNavigationRow(
            preview = preview,
            previewVisible = previewVisible,
            navigationHeight = navigationHeight,
            dark = dark,
            todayWeek = todayWeek,
            viewMode = viewMode,
            periodIndex = periodIndex,
            title = title,
            summary = summary,
            isCurrentPeriodHighlighted = isCurrentPeriodHighlighted,
            stackedTitle = largeNavigationText && monthly,
            prevEnabled = prevEnabled,
            nextEnabled = nextEnabled,
            weekControlTint = weekControlTint,
            weekDisabledTint = weekDisabledTint,
            onPrevClick = {
                if (!drag.tracking) navigationHapticView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                if (viewMode == ScheduleViewMode.MONTH) {
                    onNavigateToMonth(displayedMonthIndex - 1)
                } else if (viewMode == ScheduleViewMode.DAY) {
                    onRequestDayDate(dayPreviewDate.minusWeeks(1))
                } else {
                    stepWeek(-1)
                }
            },
            onNextClick = {
                if (!drag.tracking) navigationHapticView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                if (viewMode == ScheduleViewMode.MONTH) {
                    onNavigateToMonth(displayedMonthIndex + 1)
                } else if (viewMode == ScheduleViewMode.DAY) {
                    onRequestDayDate(dayPreviewDate.plusWeeks(1))
                } else {
                    stepWeek(+1)
                }
            },
            onSelectMode = { mode ->
                val modeChanged = mode != viewMode
                onDayOpenedFromMonthChange(false)
                if (mode == ScheduleViewMode.DAY) {
                    val target = if (isTodayWeek && todayDow in 1..7) {
                        today
                    } else {
                        semesterStartDate?.plusDays((displayedWeek - 1L) * 7L + focusedDay.coerceIn(1, 7) - 1L)
                            ?: dayPreviewDate
                    }
                    onRequestDayDate(target)
                }
                onViewModeChange(mode)
                if (mode == ScheduleViewMode.DAY && isTodayWeek && todayDow in 1..7) {
                    onFocusedDayChange(todayDow)
                }
                if (modeChanged) {
                    navigationHapticView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                }
            }
        )

        AnimatedVisibility(
            visible = viewMode != ScheduleViewMode.MONTH,
            enter = expandVertically(Motion.interactiveCriticallyDamped()) + fadeIn(Motion.eased(160)),
            exit = shrinkVertically(Motion.interactiveCriticallyDamped()) + fadeOut(Motion.exitEased(100))
        ) {
            WeekRow(preview, previewVisible, secondary = {
                AnimatedWeekProgressRuler(
                    targetProgress = week.toFloat() / totalWeeks.coerceAtLeast(1),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("preview-ruler")
                )
            }) {
                AnimatedWeekProgressRuler(
                    targetProgress = displayedWeek.toFloat() / totalWeeks.coerceAtLeast(1),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("week-ruler")
                )
            }
        }

        val showCalendar = weekStatus.hasCalendarContext || preview?.status?.hasCalendarContext == true
        AnimatedVisibility(
            visible = showCalendar,
            enter = expandVertically(Motion.interactiveCriticallyDamped()) + fadeIn(Motion.eased(Motion.DURATION_SHORT)),
            exit = shrinkVertically(Motion.interactiveCriticallyDamped()) + fadeOut(Motion.exitEased(90))
        ) {
            // 只在可见期间缓存整行，退出时两栏一同收起，避免先闪成常规教学周。
            val (shownStatus, shownPreview, showPreview) = rememberVisibleValue(
                Triple(weekStatus, preview, previewVisible), showCalendar
            )
            WeekRow(shownPreview, showPreview, secondary = {
                CalendarContextStrip(status, onCalendarContextClick, preview = true)
            }) {
                CalendarContextStrip(shownStatus, onCalendarContextClick)
            }
        }

        AnimatedVisibility(
            visible = viewMode == ScheduleViewMode.DAY,
            enter = expandVertically(Motion.interactiveCriticallyDamped()) + fadeIn(Motion.eased(160)),
            exit = shrinkVertically(Motion.interactiveCriticallyDamped()) + fadeOut(Motion.exitEased(100))
        ) {
            val chipDate = dayPreviewDate
            val chipWeek = TimeUtils.semesterWeekOrNull(semesterStart, totalWeeks, chipDate)
            DayChipRow(
                focusedDay = chipDate.dayOfWeek.value,
                todayDow = todayDow,
                highlightToday = chipWeek == todayWeek && todayWeek > 0,
                onFocusedDayChange = { day ->
                    val weekStart = chipDate.minusDays((chipDate.dayOfWeek.value - 1).toLong())
                    onRequestDayDate(weekStart.plusDays((day - 1).toLong()))
                    onFocusedDayChange(day)
                }
            )
        }

        if (viewMode != ScheduleViewMode.MONTH) {
            val headerDate = if (viewMode == ScheduleViewMode.DAY) dayPreviewDate else fallbackDayDate
            val headerDayStatuses = if (viewMode == ScheduleViewMode.DAY) {
                mapOf(
                    headerDate.dayOfWeek.value to AcademicCalendarStatusResolver.day(
                        headerDate, semesterStartDate, totalWeeks, excludedWeekSet, rawExceptionsByDate, weekLabels
                    )
                )
            } else {
                dayStatuses
            }
            WeekRow(preview, previewVisible, secondary = {
                DayHeader(days, timeWidthFor(viewMode), week, semesterStart, todayWeek == week,
                    todayDow, dates, null, Modifier.testTag("preview-day-header"))
            }) {
                DayHeader(
                    visibleDays = if (viewMode == ScheduleViewMode.DAY) SINGLE_DAY_LISTS[headerDate.dayOfWeek.value - 1]
                        else visibleDaysFor(viewMode),
                    timeWidth = timeWidthFor(viewMode),
                    currentWeek = displayedWeek,
                    semesterStart = semesterStart,
                    isTodayWeek = isTodayWeek,
                    todayDow = todayDow,
                    dayStatuses = headerDayStatuses,
                    modifier = Modifier.testTag("day-header"),
                    onDayClick = { day ->
                        onDayOpenedFromMonthChange(false)
                        if (viewMode == ScheduleViewMode.DAY) {
                            val weekStart = headerDate.minusDays((headerDate.dayOfWeek.value - 1).toLong())
                            onRequestDayDate(weekStart.plusDays((day - 1).toLong()))
                        } else {
                            semesterStartDate?.let { start ->
                                onRequestDayDate(start.plusDays((displayedWeek - 1L) * 7L + day - 1L))
                            }
                        }
                        onFocusedDayChange(day)
                        onViewModeChange(ScheduleViewMode.DAY)
                    }
                )
            }
            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        }
    }
}
