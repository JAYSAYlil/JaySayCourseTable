package com.jaysay.coursetable.ui.screen
import com.jaysay.coursetable.ui.components.AppDropdownMenu
import com.jaysay.coursetable.ui.components.AppTextButton as TextButton
import androidx.compose.material3.IconButton

import androidx.activity.compose.BackHandler
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import com.jaysay.coursetable.util.TimeUtils
import com.jaysay.coursetable.util.rememberToday
import com.jaysay.coursetable.previewWeek
import com.jaysay.coursetable.timeColumnWidth
import kotlin.math.max
import java.time.LocalDate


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
    val currentMinute = rememberCurrentMinute().value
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
    fun navigateWeek(direction: Int) {
        if (!drag.tracking) {
            onWeekChange(currentWeek + direction)
            return
        }
        val previous = drag.week
        drag.stepWeek(direction)
        if (drag.week != previous) {
            navigationHapticView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    // 生命周期感知的“今天”：跨午夜、回到前台或时区变化后自动校准今日相关展示
    // （今日列、今日徽标、定位目标），不改变用户的浏览周次/月份/滚动位置。
    val today = rememberToday().value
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
    val fallbackDayDate = remember(semesterStart, totalWeeks, currentWeek, focusedDay) {
        val start = TimeUtils.semesterWeekStartOrNull(semesterStart)
        start?.plusDays(((currentWeek.coerceAtLeast(1) - 1) * 7L) + focusedDay.coerceIn(1, 7) - 1L)
            ?: LocalDate.now()
    }
    val dayPreviewDate = dayController?.displayDate ?: fallbackDayDate
    fun requestDayDate(date: LocalDate) {
        dayController?.navigateTo(date)
    }
    val displayedWeek = if (viewMode == ScheduleViewMode.DAY) {
        TimeUtils.semesterWeekOrNull(semesterStart, totalWeeks, dayPreviewDate) ?: currentWeek
    } else {
        currentWeek
    }
        ?: currentWeek
    val displayedCourses = remember(courses, searchQuery) { CourseSearch.filter(courses, searchQuery) }
    val displayedCoursesByDay = remember(displayedCourses) {
        displayedCourses.groupBy(Course::dayOfWeek)
    }

    var viewMenuExpanded by remember { mutableStateOf(false) }
    fun visibleDaysFor(mode: ScheduleViewMode) = when (mode) {
        ScheduleViewMode.WORK_WEEK -> (1..5).toList()
        ScheduleViewMode.DAY -> listOf(focusedDay.coerceIn(1, 7))
        ScheduleViewMode.WEEK, ScheduleViewMode.MONTH -> (1..7).toList()
    }
    // 不显示时间段模式只留“节数 + 节”，栏位可以明显收窄（省下的宽度全部给课程列）。
    fun timeWidthFor(mode: ScheduleViewMode) = timeColumnWidth(mode, hideTimeSlots).dp
    // The seven-day columns are narrow, so they need more vertical room to show
    // course, teacher and classroom text without truncation.
    fun cellHeightFor(mode: ScheduleViewMode) = when (mode) {
        ScheduleViewMode.WEEK -> 106.dp
        ScheduleViewMode.WORK_WEEK -> 116.dp
        ScheduleViewMode.DAY -> 100.dp
        ScheduleViewMode.MONTH -> 106.dp
    }
    // Header counts must use the same date resolver as the rendered grid so that
    // cancellations, suspended weeks and makeup classes stay in sync in every view.
    val calendarWeek = if (viewMode == ScheduleViewMode.DAY) displayedWeek else currentWeek
    val weekCourses = remember(
        displayedCoursesByDay, calendarWeek, semesterStart, totalWeeks, excludedWeekSet, dateExceptions
    ) {
        val start = TimeUtils.semesterWeekStartOrNull(semesterStart)
        if (start == null) emptyList() else (0L..6L).flatMap { dayOffset ->
            val date = start.plusDays((calendarWeek - 1L) * 7L + dayOffset)
            ScheduleDateResolver.coursesOn(
                displayedCoursesByDay[date.dayOfWeek.value].orEmpty(),
                semesterStart, totalWeeks, excludedWeekSet, dateExceptions, date
            ).map { it.course }
        }
    }
    val weekStatus = remember(calendarWeek, semesterStart, totalWeeks, excludedWeekSet, dateExceptions, weekLabels) {
        AcademicCalendarStatusResolver.week(
            calendarWeek, semesterStart, totalWeeks, excludedWeekSet, dateExceptions, weekLabels
        )
    }
    val dayStatuses = remember(currentWeek, semesterStart, totalWeeks, excludedWeekSet, dateExceptions, weekLabels) {
        val start = TimeUtils.semesterWeekStartOrNull(semesterStart)
        if (start == null) emptyMap() else (1..7).associateWith { day ->
            val date = start.plusDays((currentWeek - 1L) * 7L + day - 1L)
            AcademicCalendarStatusResolver.day(
                date, semesterStart, totalWeeks, excludedWeekSet, dateExceptions, weekLabels
            )
        }
    }
    // 已应用自定义预设色的最终配色映射：周/日/月/详情共用同一算法与结果。
    val colorMap = remember(courses, dark) { buildResolvedCourseColorMap(courses, dark) }
    // 月视图跨度：从开学月份到学期最后一个月。
    val semesterStartDate = TimeUtils.semesterWeekStartOrNull(semesterStart)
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
    val displayedMonthIndex = if (viewMode == ScheduleViewMode.MONTH && courses.isNotEmpty()) {
        val serial = monthRequestSerial
        rememberSyncedMonthPage(monthPagerState, monthAnchorIndex, serial, monthCount) { page ->
            // 同帧已收到按钮命令时，旧手势的停稳回调不能覆盖新目标。
            if (serial == monthRequestSerial) monthAnchorEpoch = monthOf(page).toEpochDay()
        }
    } else monthAnchorIndex.coerceIn(0, monthCount - 1)
    val displayedMonthDate = monthOf(displayedMonthIndex)

    val preparedSchedule = remember(displayedCourses, semesterStart, totalWeeks, excludedWeekSet, dateExceptions) {
        ScheduleDateResolver.prepare(displayedCourses, semesterStart, totalWeeks, excludedWeekSet, dateExceptions)
    }
    val monthCourseCount = if (viewMode == ScheduleViewMode.MONTH && firstMonthStart != null) {
        val monthCourseCounts = remember(preparedSchedule, firstMonthStart, monthCount) {
            IntArray(monthCount) { index ->
                val start = monthOf(index)
                (0 until start.lengthOfMonth()).sumOf { offset ->
                    preparedSchedule.coursesOn(start.plusDays(offset.toLong())).size
                }
            }
        }
        monthCourseCounts.getOrElse(displayedMonthIndex) { 0 }
    } else 0

    val isTodayWeek = currentWeek == todayWeek
    // 浏览非今日日期（周/月/日视图各自口径）时，顶栏直接展示“回到今天”。
    val awayFromToday = when (viewMode) {
        ScheduleViewMode.MONTH -> displayedMonthDate != today.withDayOfMonth(1)
        ScheduleViewMode.DAY -> dayPreviewDate != today
        else -> currentWeek != todayWeek
    }
    val weekControlTint = MaterialTheme.colorScheme.primary
    val weekDisabledTint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.38f else 0.3f)

    if (viewMode == ScheduleViewMode.DAY && dayOpenedFromMonth) {
        BackHandler {
            // 返回到当前显示日期所在月份的月视图。
            monthAnchorEpoch = dayPreviewDate.withDayOfMonth(1).toEpochDay()
            onViewModeChange(ScheduleViewMode.MONTH)
        }
    }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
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
                .safeDrawingPadding()
                .onSizeChanged { viewport = it }.testTag("course-table-screen")
        ) {
        val next = previewScroll?.let { previewWeek(currentWeek, totalWeeks) }
        val preview = remember(next, viewMode, courses, semesterStart, totalWeeks, excludedWeekSet, dateExceptions, weekLabels) {
            next?.let {
                WeekPreview(it, visibleDaysFor(viewMode), courses, semesterStart, totalWeeks,
                    excludedWeekSet, dateExceptions, weekLabels)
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
                onSearchQueryChange = { searchQuery = it },
                onTableMenuClick = onTableMenuClick,
                onAddCourseClick = onAddCourseClick,
                onImportClick = onImportClick,
                onLocateToday = {
                    // 月视图有独立的月份锚点；定位今天时同步月份，否则只回写周次不会改变月页。
                    if (viewMode == ScheduleViewMode.MONTH) {
                        navigateToMonth(monthIndexOf(today.withDayOfMonth(1)))
                    }
                    if (viewMode == ScheduleViewMode.DAY) {
                        // Controller 自己负责学期边界钳制；新的定位命令会立即打断旧手势/动画。
                        requestDayDate(today)
                    }
                    onLocateToday()
                },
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
            // Convert each actual line size separately: Android's nonlinear font scaling
            // makes converting the sum as one large sp value underestimate small text.
            val navigationHeight = if (largeNavigationText) with(navigationDensity) {
                18.sp.toDp() * 2 + 13.sp.toDp()
            } + 28.dp else 58.dp
            val isCurrentPeriodHighlighted = if (viewMode == ScheduleViewMode.MONTH) {
                displayedMonthDate == today.withDayOfMonth(1)
            } else todayWeek > 0 && (if (viewMode == ScheduleViewMode.DAY) displayedWeek else currentWeek) == todayWeek
            val scheme = MaterialTheme.colorScheme
            val capsuleColor by animateColorAsState(
                if (isCurrentPeriodHighlighted) scheme.primaryContainer.copy(alpha = if (dark) 0.92f else 0.88f)
                else scheme.surfaceVariant.copy(alpha = if (dark) 0.76f else 0.62f), Motion.eased(170))
            val borderColor by animateColorAsState(
                if (isCurrentPeriodHighlighted) scheme.primary.copy(alpha = if (dark) 0.62f else 0.36f)
                else scheme.outlineVariant.copy(alpha = 0.72f), Motion.eased(170))
            val borderWidth by animateDpAsState(if (isCurrentPeriodHighlighted) 1.dp else 0.75.dp, Motion.eased(170))
            val titleColor by animateColorAsState(
                if (isCurrentPeriodHighlighted) scheme.onPrimaryContainer else scheme.onSurface, Motion.eased(170))
            val summaryColor by animateColorAsState(
                if (isCurrentPeriodHighlighted) scheme.primary else scheme.onSurfaceVariant, Motion.eased(170))
            val previousPress = remember { MutableInteractionSource() }
            val nextPress = remember { MutableInteractionSource() }
            val leftPressed by previousPress.collectIsPressedAsState()
            val rightPressed by nextPress.collectIsPressedAsState()
            val pressDirection = rightPressed.compareTo(leftPressed).toFloat()
            val monthly = viewMode == ScheduleViewMode.MONTH
            val periodIndex = if (monthly) displayedMonthIndex else displayedWeek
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
                            onClick = {
                                if (!drag.tracking) navigationHapticView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                                if (viewMode == ScheduleViewMode.MONTH) {
                                    navigateToMonth(displayedMonthIndex - 1)
                                } else if (viewMode == ScheduleViewMode.DAY) {
                                    requestDayDate(dayPreviewDate.minusWeeks(1))
                                } else {
                                    navigateWeek(-1)
                                }
                            },
                            enabled = when (viewMode) {
                                ScheduleViewMode.MONTH -> displayedMonthIndex > 0
                                ScheduleViewMode.DAY -> displayedWeek > 1
                                else -> currentWeek > 1
                            },
                            interactionSource = previousPress,
                            modifier = Modifier.size(46.dp).pressScale(previousPress, 0.94f)
                        ) {
                            Icon(
                                Icons.Rounded.ChevronLeft,
                                stringResource(if (viewMode == ScheduleViewMode.MONTH) R.string.month_prev_month else R.string.course_prev_week),
                                tint = if (viewMode == ScheduleViewMode.MONTH) {
                                    if (displayedMonthIndex > 0) weekControlTint else weekDisabledTint
                                } else if ((if (viewMode == ScheduleViewMode.DAY) displayedWeek else currentWeek) > 1) {
                                    weekControlTint
                                } else weekDisabledTint,
                                modifier = Modifier.size(27.dp)
                            )
                        }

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
                                R.string.course_week_label_count, weekStatus.label, weekCourses.size
                            )
                            weekStatus.dateAdjustmentCount > 0 -> stringResource(
                                R.string.course_week_adjustment_count,
                                weekCourses.size,
                                weekStatus.dateAdjustmentCount
                            )
                            else -> stringResource(R.string.course_week_course_count, weekCourses.size)
                        }
                        PeriodTitle(Modifier.weight(1f).fillMaxHeight(), viewMode,
                            periodIndex, title, summary,
                            titleColor, summaryColor, largeNavigationText && monthly)
                        IconButton(
                            onClick = {
                                if (!drag.tracking) navigationHapticView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                                if (viewMode == ScheduleViewMode.MONTH) {
                                    navigateToMonth(displayedMonthIndex + 1)
                                } else if (viewMode == ScheduleViewMode.DAY) {
                                    requestDayDate(dayPreviewDate.plusWeeks(1))
                                } else {
                                    navigateWeek(+1)
                                }
                            },
                            enabled = when (viewMode) {
                                ScheduleViewMode.MONTH -> displayedMonthIndex < monthCount - 1
                                ScheduleViewMode.DAY -> displayedWeek < totalWeeks
                                else -> currentWeek < totalWeeks
                            },
                            interactionSource = nextPress,
                            modifier = Modifier.size(46.dp).pressScale(nextPress, 0.94f)
                        ) {
                            Icon(
                                Icons.Rounded.ChevronRight,
                                stringResource(if (viewMode == ScheduleViewMode.MONTH) R.string.month_next_month else R.string.course_next_week),
                                tint = if (viewMode == ScheduleViewMode.MONTH) {
                                    if (displayedMonthIndex < monthCount - 1) weekControlTint else weekDisabledTint
                                } else if ((if (viewMode == ScheduleViewMode.DAY) displayedWeek else currentWeek) < totalWeeks) {
                                    weekControlTint
                                } else weekDisabledTint,
                                modifier = Modifier.size(27.dp)
                            )
                        }
                    }
                }
                Box {
                    val viewBtnInteraction = remember { MutableInteractionSource() }
                    val modeDescription = stringResource(R.string.course_view_mode_current_desc, viewMode.label)
                    val buttonScale by animateFloatAsState(if (viewMenuExpanded) 0.94f else 1f, Motion.snappy())
                    val rotation by animateFloatAsState(if (viewMenuExpanded) 15f else 0f, Motion.snappy())
                    val buttonColor by animateColorAsState(
                        if (viewMenuExpanded) scheme.primary else scheme.primaryContainer.copy(alpha = if (dark) 0.86f else 0.76f),
                        Motion.eased(220))
                    val iconColor by animateColorAsState(
                        if (viewMenuExpanded) scheme.onPrimary else scheme.onPrimaryContainer, Motion.eased(220))
                    val buttonBorder by animateColorAsState(
                        if (viewMenuExpanded) scheme.primary else scheme.primary.copy(alpha = if (dark) 0.56f else 0.32f),
                        Motion.eased(220))
                    Surface(
                        onClick = { viewMenuExpanded = true },
                        interactionSource = viewBtnInteraction,
                        modifier = Modifier.fillMaxHeight().aspectRatio(1f)
                            .pressScale(viewBtnInteraction, 0.94f)
                            .graphicsLayer { scaleX = buttonScale; scaleY = buttonScale }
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
                                    modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = rotation })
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
                                    val modeChanged = mode != viewMode
                                    dayOpenedFromMonth = false
                                    if (mode == ScheduleViewMode.DAY) {
                                        val target = if (isTodayWeek && todayDow in 1..7) {
                                            today
                                        } else {
                                            val start = TimeUtils.semesterWeekStartOrNull(semesterStart)
                                            start?.plusDays((currentWeek - 1L) * 7L + focusedDay.coerceIn(1, 7) - 1L)
                                                ?: dayPreviewDate
                                        }
                                        requestDayDate(target)
                                    }
                                    onViewModeChange(mode)
                                    if (mode == ScheduleViewMode.DAY && isTodayWeek && todayDow in 1..7) {
                                        onFocusedDayChange(todayDow)
                                    }
                                    viewMenuExpanded = false
                                    if (modeChanged) {
                                        navigationHapticView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                                    }
                                }
                            )
                        }
                    }
                }
                }
            }

            AnimatedVisibility(
                visible = viewMode != ScheduleViewMode.MONTH,
                enter = expandVertically(Motion.interactiveCriticallyDamped()) + fadeIn(Motion.eased(160)),
                exit = shrinkVertically(Motion.interactiveCriticallyDamped()) + fadeOut(Motion.exitEased(100))
            ) {
                val animatedWeekProgress by animateFloatAsState(
                    targetValue = displayedWeek.toFloat() / totalWeeks.coerceAtLeast(1),
                    animationSpec = Motion.interactive(),
                    label = "weekProgress"
                )
                WeekRow(preview, previewVisible, secondary = {
                    val progress by animateFloatAsState(
                        week.toFloat() / totalWeeks.coerceAtLeast(1), Motion.interactive(), label = "previewProgress"
                    )
                    WeekProgressRuler(progress, Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("preview-ruler"))
                }) {
                    WeekProgressRuler(animatedWeekProgress, Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("week-ruler"))
                }
            }

            AnimatedVisibility(
                visible = weekStatus.hasCalendarContext || preview?.status?.hasCalendarContext == true,
                enter = expandVertically(Motion.interactiveCriticallyDamped()) + fadeIn(Motion.eased(Motion.DURATION_SHORT)),
                exit = shrinkVertically(Motion.interactiveCriticallyDamped()) + fadeOut(Motion.exitEased(90))
            ) {
                WeekRow(preview, previewVisible, secondary = {
                    CalendarContextStrip(status, onCalendarContextClick, preview = true)
                }) {
                    CalendarContextStrip(weekStatus, onCalendarContextClick)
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
                        // 星期条是周内导航：跳到显示周的同星期数那一天。
                        val weekStart = chipDate.minusDays((chipDate.dayOfWeek.value - 1).toLong())
                        requestDayDate(weekStart.plusDays((day - 1).toLong()))
                        onFocusedDayChange(day)
                    }
                )
            }

            // 月视图不展示课程表头（星期标题由月历自带），周导航胶囊与进度条仍然保留。
            if (viewMode != ScheduleViewMode.MONTH) {
                val headerDate = if (viewMode == ScheduleViewMode.DAY) dayPreviewDate else fallbackDayDate
                val headerWeek = TimeUtils.semesterWeekOrNull(semesterStart, totalWeeks, headerDate) ?: currentWeek
                val headerDayStatuses = if (viewMode == ScheduleViewMode.DAY) {
                    mapOf(
                        headerDate.dayOfWeek.value to AcademicCalendarStatusResolver.day(
                            headerDate, semesterStart, totalWeeks, excludedWeekSet, dateExceptions, weekLabels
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
                        visibleDays = if (viewMode == ScheduleViewMode.DAY) listOf(headerDate.dayOfWeek.value)
                            else remember(viewMode) { visibleDaysFor(viewMode) },
                        timeWidth = timeWidthFor(viewMode),
                        currentWeek = if (viewMode == ScheduleViewMode.DAY) headerWeek else currentWeek,
                        semesterStart = semesterStart,
                        isTodayWeek = if (viewMode == ScheduleViewMode.DAY) headerWeek == todayWeek && todayWeek > 0 else isTodayWeek,
                        todayDow = todayDow,
                        dayStatuses = headerDayStatuses,
                        modifier = Modifier.testTag("day-header"),
                        onDayClick = { day ->
                            dayOpenedFromMonth = false
                            if (viewMode == ScheduleViewMode.DAY) {
                                val weekStart = headerDate.minusDays((headerDate.dayOfWeek.value - 1).toLong())
                                requestDayDate(weekStart.plusDays((day - 1).toLong()))
                            } else {
                                TimeUtils.semesterWeekStartOrNull(semesterStart)?.let { start ->
                                    requestDayDate(start.plusDays((currentWeek - 1L) * 7L + day - 1L))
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
                        .verticalScroll(scroll, enabled = active && !drag.active && !drag.armed)) {
                        TableGrid(
                            displayed.entries, colorMap, displayed.days, timeWidthFor(viewMode), cellHeightFor(viewMode), displayed.week,
                            onCourseClick = { if (active) onWeekCourseClick(it, displayed.week) }, onEmptyCellClick = { _, _ -> },
                            periodTimes = periodTimes, dark = dark, todayWeek = todayWeek, todayDow = todayDow,
                            viewMode = viewMode, hasCustomBackground = customBackground != null,
                            weekCardCompactInfo = weekCardCompactInfo, hideTimeSlots = hideTimeSlots,
                            useHero = false, preview = true,
                            drag = drag.takeUnless { !active || (displayed.status.suspended && displayed.status.makeupCount == 0) }
                        )
                    }
                }
            }) {
                AnimatedContent(
                    targetState = viewMode,
                    modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    (fadeIn(Motion.eased(180)) + scaleIn(Motion.interactive(), 0.985f)) togetherWith
                        fadeOut(Motion.exitEased(110))
                },
                label = "viewModeContent"
            ) { mode ->
                val active = mode == viewMode
                if (mode == ScheduleViewMode.MONTH) {
                    // 月视图：左右滑动按月翻页，跨度为开学月份到学期最后一个月；
                    // 头部胶囊显示“某年某月”，月内课程格沿用周视图同口径。
                    val monthFling = PagerDefaults.flingBehavior(
                        state = monthPagerState,
                        // 月视图同样保持“一次手势一页”，避免快速甩动越过月份后
                        // 外部锚点回写与 Pager 产生竞态。
                        pagerSnapDistance = PagerSnapDistance.atMost(1),
                        snapAnimationSpec = spring(dampingRatio = 0.92f, stiffness = 620f),
                        decayAnimationSpec = exponentialDecay(frictionMultiplier = 8f)
                    )
                    HorizontalPager(
                        state = monthPagerState,
                        flingBehavior = monthFling,
                        modifier = Modifier.fillMaxSize().testTag("month-swipe-area"),
                        beyondViewportPageCount = 1,
                        key = { page -> monthOf(page).toEpochDay() }
                    ) { page ->
                        val pageMonthStart = monthOf(page)
                        MonthGrid(
                            // 相邻页只预热布局，避免重叠日期在无障碍树中重复出现。
                            modifier = Modifier.fillMaxSize().then(
                                if (page == monthPagerState.currentPage) Modifier.testTag("month-grid")
                                else Modifier.clearAndSetSemantics { }
                            ),
                            preparedSchedule = preparedSchedule,
                            courses = displayedCourses,
                            courseColors = colorMap,
                            monthStart = pageMonthStart,
                            totalWeeks = totalWeeks,
                            semesterStart = semesterStart,
                            excludedWeekSet = excludedWeekSet,
                            dateExceptions = dateExceptions,
                            weekLabels = weekLabels,
                            dark = dark,
                            onDayClick = { date ->
                                // 点击某天：跳到该天所在周并切到单日视图；记住来源月供返回使用。
                                dayOpenedFromMonth = true
                                monthAnchorEpoch = pageMonthStart.toEpochDay()
                                requestDayDate(date)
                                onWeekChange(TimeUtils.semesterWeekOrNull(semesterStart, totalWeeks, date) ?: 1)
                                onFocusedDayChange(date.dayOfWeek.value)
                                onViewModeChange(ScheduleViewMode.DAY)
                            }
                        )
                    }
                } else if (mode == ScheduleViewMode.DAY) {
                    // 日视图：左右滑动按天翻页，一周滑完自动切到下一周。
                    // 周次/星期回写副作用只在日视图可见时激活（见 DayViewControllerEffects）。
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
                            timeWidth = timeWidthFor(mode),
                            cellHeight = cellHeightFor(mode),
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
                            dateExceptions = dateExceptions
                        )
                    }
                } else {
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
                        displayedCoursesByDay = displayedCoursesByDay,
                        colorMap = colorMap,
                        visibleDays = remember(mode) { visibleDaysFor(mode) },
                        timeWidth = timeWidthFor(mode),
                        cellHeight = cellHeightFor(mode),
                        currentWeek = sourceWeek,
                        totalWeeks = totalWeeks,
                        onWeekChange = onWeekChange,
                        onCourseClick = onWeekCourseClick,
                        onEmptyCellClick = if (readOnlyMessage == null) onAddCourseAt else ({ _, _ -> }),
                        periodTimes = periodTimes,
                        dark = dark,
                        todayWeek = todayWeek,
                        todayDow = todayDow,
                        viewMode = mode,
                        hasCustomBackground = customBackground != null,
                        weekCardCompactInfo = weekCardCompactInfo,
                        hideTimeSlots = hideTimeSlots,
                        searchQuery = searchQuery,
                        onClearSearch = { searchQuery = "" },
                        semesterStart = semesterStart,
                        excludedWeekSet = excludedWeekSet,
                        dateExceptions = dateExceptions,
                        weekLabels = weekLabels
                    )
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
    displayedCoursesByDay: Map<Int, List<Course>>,
    colorMap: Map<String, Color>,
    visibleDays: List<Int>,
    timeWidth: Dp,
    cellHeight: Dp,
    currentWeek: Int,
    totalWeeks: Int,
    onWeekChange: (Int) -> Unit,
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
    dateExceptions: List<ScheduleDateException>,
    weekLabels: Map<Int, String>
) {

    val pagerState = rememberPagerState(
        initialPage = (currentWeek - 1).coerceIn(0, (totalWeeks - 1).coerceAtLeast(0))
    ) { totalWeeks.coerceAtLeast(1) }

    SyncSchedulePager(pagerState, currentWeek - 1, totalWeeks, active) { page ->
        onWeekChange(page + 1)
    }

    // 纵向滚动状态独立于周次：翻页时保持当前位置不重置，
    // 离开详情页或 Activity 重建时也能恢复到原位置。
    val dragging = drag.active
    HorizontalPager(
        state = pagerState,
        userScrollEnabled = !dragging && !drag.armed,
        flingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            pagerSnapDistance = PagerSnapDistance.atMost(1),
            snapAnimationSpec = Motion.momentum(),
            decayAnimationSpec = exponentialDecay(frictionMultiplier = 10f)
        ),
        modifier = modifier.testTag("week-swipe-area"),
        key = { it + 1 },
        beyondViewportPageCount = 1
    ) { pageIndex ->
        val requestedWeek = if (dragging && pageIndex + 1 == currentWeek) drag.week else pageIndex + 1
        AnimatedContent(requestedWeek, transitionSpec = {
            val sign = if (targetState > initialState) 1 else -1
            (slideInHorizontally(tween(170)) { sign * it / 8 } + fadeIn(tween(170))) togetherWith
                (slideOutHorizontally(tween(170)) { -sign * it / 8 } + fadeOut(tween(170)))
        }, label = "dragWeek") { displayedWeek ->
            val displayedStatus = remember(
                displayedWeek, semesterStart, totalWeeks, excludedWeekSet, dateExceptions, weekLabels
            ) {
                AcademicCalendarStatusResolver.week(
                    displayedWeek, semesterStart, totalWeeks, excludedWeekSet, dateExceptions, weekLabels
                )
            }
            val resolvedCourses = remember(
                visibleDays, displayedCoursesByDay, displayedWeek, semesterStart, totalWeeks,
                excludedWeekSet, dateExceptions, searchQuery
            ) {
                resolveWeekGroups(visibleDays, displayedCoursesByDay, displayedWeek, semesterStart,
                    totalWeeks, excludedWeekSet, dateExceptions, searchQuery).values.flatten()
            }
            val content = when {
                displayedStatus.suspended && displayedStatus.makeupCount == 0 -> WeekContent.SUSPENDED
                displayedCourses.isEmpty() -> WeekContent.NO_RESULTS
                else -> WeekContent.GRID
            }
            AnimatedContent(
                targetState = content,
                transitionSpec = { fadeIn(Motion.eased(160)) togetherWith fadeOut(Motion.exitEased(100)) },
                label = "weekContent"
            ) { state ->
                when (state) {
                    WeekContent.SUSPENDED -> {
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
                                displayedStatus.label ?: stringResource(
                                    R.string.course_week_suspended, displayedWeek
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    WeekContent.NO_RESULTS -> {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                stringResource(R.string.course_search_no_match, searchQuery),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = onClearSearch) {
                                Text(stringResource(R.string.course_search_clear))
                            }
                        }
                    }
                    WeekContent.GRID -> {
                        Column(
                            modifier = Modifier.fillMaxSize().verticalScroll(scrollState, enabled = !dragging && !drag.armed)
                                .testTag(
                                    if (pageIndex == pagerState.settledPage) "schedule-scroll"
                                    else "schedule-scroll-$displayedWeek"
                                )
                        ) {
                            TableGrid(
                                courses = resolvedCourses,
                                drag = drag.takeIf { displayedWeek == requestedWeek && active && canMove && content == WeekContent.GRID && pageIndex + 1 == currentWeek &&
                                    pageIndex == pagerState.settledPage && !pagerState.isScrollInProgress },
                                colorMap = colorMap,
                                visibleDays = visibleDays,
                                timeWidth = timeWidth,
                                cellHeight = cellHeight,
                                currentWeek = displayedWeek,
                                onCourseClick = { onCourseClick(it, displayedWeek) },
                                selectedKey = selectedKey.takeIf { displayedWeek == selectedWeek },
                                useHero = !parallel,
                                onEmptyCellClick = onEmptyCellClick,
                                periodTimes = periodTimes,
                                dark = dark,
                                todayWeek = todayWeek,
                                todayDow = todayDow,
                                viewMode = viewMode,
                                hasCustomBackground = hasCustomBackground,
                                weekCardCompactInfo = weekCardCompactInfo,
                                hideTimeSlots = hideTimeSlots
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class WeekContent { SUSPENDED, NO_RESULTS, GRID }
