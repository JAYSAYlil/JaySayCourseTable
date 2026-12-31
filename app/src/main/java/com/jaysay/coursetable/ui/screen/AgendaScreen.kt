package com.jaysay.coursetable.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.model.AgendaCourseInstance
import com.jaysay.coursetable.data.model.AgendaDateGroup
import com.jaysay.coursetable.data.model.AgendaListCalculator
import com.jaysay.coursetable.data.model.AgendaSection
import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.model.ScheduleDateException
import com.jaysay.coursetable.data.preferences.AppPreferences
import com.jaysay.coursetable.data.preferences.PeriodTime
import com.jaysay.coursetable.ui.components.AppPanel
import com.jaysay.coursetable.ui.components.AppTextButton as TextButton
import com.jaysay.coursetable.ui.components.AppSearchField
import com.jaysay.coursetable.ui.components.HeroRegistry
import com.jaysay.coursetable.ui.theme.AppSpacing
import com.jaysay.coursetable.ui.theme.Motion
import com.jaysay.coursetable.ui.theme.buildResolvedCourseColorMap
import com.jaysay.coursetable.ui.theme.pressScale
import com.jaysay.coursetable.util.TimeUtils
import com.jaysay.coursetable.util.rememberSharedToday
import java.time.LocalDate

/**
 * 独立的手机日程列表视图。
 *
 * 传入 [searchQuery] 和 [onSearchQueryChange] 时可作为受控组件接入现有搜索状态；
 * 两者都不传时则自带可恢复的本地搜索框。该屏幕不读写课表、偏好或提醒数据。
 */
@Composable
fun AgendaScreen(
    courses: List<Course>,
    onCourseClick: (AgendaCourseInstance) -> Unit,
    modifier: Modifier = Modifier,
    periodTimes: List<PeriodTime> = AppPreferences.defaultPeriods(),
    semesterStart: String = TimeUtils.currentWeekStartDate(),
    totalWeeks: Int = 20,
    excludedWeeks: List<Int> = emptyList(),
    dateExceptions: List<ScheduleDateException> = emptyList(),
    searchQuery: String? = null,
    onSearchQueryChange: ((String) -> Unit)? = null,
    today: LocalDate = rememberSharedToday().value
) {
    var localSearchQuery by rememberSaveable { mutableStateOf("") }
    val query = searchQuery ?: localSearchQuery
    val onQueryChange: (String) -> Unit = { value ->
        if (onSearchQueryChange != null) onSearchQueryChange(value) else localSearchQuery = value
    }
    val baseGroups = remember(courses, periodTimes, semesterStart, totalWeeks, excludedWeeks, dateExceptions, today) {
        AgendaListCalculator.calculate(
            courses = courses,
            periods = periodTimes,
            semesterStart = semesterStart,
            totalWeeks = totalWeeks,
            fromDate = today,
            excludedWeeks = excludedWeeks.toSet(),
            exceptions = dateExceptions,
            searchQuery = ""
        )
    }
    val groups = remember(baseGroups, query) {
        AgendaListCalculator.filterGroups(baseGroups, query)
    }

    val dark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val colors = remember(courses, dark) { buildResolvedCourseColorMap(courses, dark) }
    Column(modifier = modifier.fillMaxSize()) {
        AppSearchField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.screenH, vertical = AppSpacing.md)
                .testTag("agenda-search"),
            placeholderText = stringResource(R.string.agenda_search_label),
            clearContentDescription = stringResource(R.string.agenda_button_clear_search)
        )
        AnimatedContent(
            targetState = groups,
            contentKey = { it.isEmpty() },
            modifier = Modifier.weight(1f),
            transitionSpec = { fadeIn(Motion.eased(160)) togetherWith fadeOut(Motion.exitEased(110)) },
            label = "agendaResults"
        ) { results ->
            if (results.isEmpty()) {
                AgendaEmptyState(query = query, onClearSearch = { onQueryChange("") })
            } else {
                AgendaList(results, colors, onCourseClick, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun AgendaEmptyState(query: String, onClearSearch: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(AppSpacing.screenH)
            .testTag("agenda-empty"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (query.isBlank()) stringResource(R.string.agenda_empty_no_courses) else stringResource(R.string.agenda_empty_no_match, query),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (query.isNotBlank()) {
            Text(
                text = stringResource(R.string.agenda_empty_hint_search),
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AnimatedVisibility(query.isNotBlank(), enter = fadeIn(Motion.eased(160)), exit = fadeOut(Motion.exitEased(110))) {
            TextButton(onClick = onClearSearch, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.agenda_button_clear_search))
            }
        }
    }
}

@Composable
private fun AgendaList(
    groups: List<AgendaDateGroup>,
    colors: Map<String, Color>,
    onCourseClick: (AgendaCourseInstance) -> Unit,
    modifier: Modifier = Modifier
) {
    val groupsBySection = remember(groups) { groups.groupBy { it.section } }
    LazyColumn(
        modifier = modifier.testTag("agenda-list"),
        contentPadding = PaddingValues(start = AppSpacing.screenH, end = AppSpacing.screenH, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
    ) {
        AgendaSection.entries.forEach { section ->
            val sectionGroups = groupsBySection[section].orEmpty()
            if (sectionGroups.isNotEmpty()) {
                item(key = "agenda-section-${section.name}") {
                    Text(
                        text = section.label,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(sectionGroups, key = { "agenda-date-${it.date}" }) { group ->
                    AgendaDateCard(group, colors, onCourseClick)
                }
            }
        }
    }
}

@Composable
private fun AgendaDateCard(group: AgendaDateGroup, colors: Map<String, Color>, onCourseClick: (AgendaCourseInstance) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
        Text(
            text = stringResource(
                R.string.agenda_date_header,
                formatDate(group.date),
                TimeUtils.getDayName(group.date.dayOfWeek.value),
                group.week
            ),
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        group.courses.forEach { instance ->
            // 不能只传 Course：同一门课在日程中会出现多次，编辑范围必须从用户点中的这一周开始。
            val color = colors[instance.course.uniqueKey] ?: MaterialTheme.colorScheme.surface
            AgendaCourseCard(instance, color) { onCourseClick(instance) }
        }
    }
}

@Composable
private fun AgendaCourseCard(instance: AgendaCourseInstance, color: Color, onClick: () -> Unit) {
    val course = instance.course
    val teacherDescription = stringResource(R.string.agenda_a11y_teacher, course.teacher)
    val classroomDescription = stringResource(R.string.agenda_a11y_classroom, course.classroom)
    val doubleTapHint = stringResource(R.string.agenda_a11y_double_tap_detail)
    val details = remember(
        course.courseName, instance.date, instance.timeLabel, instance.periodLabel,
        course.teacher, course.classroom, teacherDescription, classroomDescription, doubleTapHint
    ) {
        buildList {
            add(course.courseName)
            add(formatDate(instance.date))
            add(TimeUtils.getDayName(instance.date.dayOfWeek.value))
            add(instance.timeLabel)
            add(instance.periodLabel)
            if (course.teacher.isNotBlank()) add(teacherDescription)
            if (course.classroom.isNotBlank()) add(classroomDescription)
            add(doubleTapHint)
        }.joinToString("，")
    }
    val coordsRef = remember(instance, color) { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(coordsRef) {
        onDispose {
            coordsRef[0]?.let { HeroRegistry.unregisterCard(course.seriesKey, it) }
        }
    }
    val interactionSource = remember { MutableInteractionSource() }
    CourseListPanel(
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("agenda-course-${course.courseId}-${instance.date}")
            .semantics(mergeDescendants = true) { contentDescription = details }
            .onGloballyPositioned { coords ->
                if (coordsRef[0] !== coords) {
                    coordsRef[0]?.let { HeroRegistry.unregisterCard(course.seriesKey, it) }
                    coordsRef[0] = coords
                    HeroRegistry.registerCard(course.seriesKey, coords, color)
                }
            }
            .pressScale(interactionSource, 0.97f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = {
                    // 同系列多周可同时可见，飞行起点以点击瞬间实际位置为准，滚动期零 boundsInRoot 调用。
                    val liveRect = coordsRef[0]?.takeIf { it.isAttached }?.boundsInRoot()
                    if (liveRect != null && !liveRect.isEmpty) {
                        HeroRegistry.beginForward(course.seriesKey, liveRect, color, coordsRef[0])
                    } else {
                        HeroRegistry.beginForward(course.seriesKey)
                    }
                    onClick()
                }
            )
    ) {
        Text(
            text = course.courseName,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "${instance.timeLabel} · ${instance.periodLabel}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary
        )
        if (course.teacher.isNotBlank()) {
            Text(
                text = stringResource(R.string.agenda_label_teacher, course.teacher),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (course.classroom.isNotBlank()) {
            Text(
                text = stringResource(R.string.agenda_label_classroom, course.classroom),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun CourseListPanel(color: Color, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    AppPanel(modifier) {
        // 使用 drawBehind 绘制左侧竖条，消除 IntrinsicSize.Min 双重测量与 Spacer 节点。
        Column(
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    val inset = 14.dp.toPx()
                    val barW = 4.dp.toPx()
                    val barH = (size.height - inset * 2f).coerceAtLeast(0f)
                    if (barH > 0f) {
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(inset, inset),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }
                .padding(start = 14.dp + 4.dp + AppSpacing.md, top = 14.dp, end = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content
        )
    }
}

private fun formatDate(date: LocalDate): String = "${date.monthValue}月${date.dayOfMonth}日"
