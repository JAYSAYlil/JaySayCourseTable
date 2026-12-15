@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.jaysay.coursetable.ui.components
import com.jaysay.coursetable.ui.components.AppModalBottomSheet as ModalBottomSheet
import com.jaysay.coursetable.ui.components.AppTextField as OutlinedTextField
import com.jaysay.coursetable.ui.components.AppTextButton as TextButton
import com.jaysay.coursetable.ui.components.AppIconButton as IconButton

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.graphics.TransformOrigin
import com.jaysay.coursetable.ui.theme.AppSpacing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.jaysay.coursetable.ui.theme.pressScale
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.model.AgendaCourseSlot
import com.jaysay.coursetable.data.model.TodayAgenda
import com.jaysay.coursetable.data.model.TodayAgendaPhase
import com.jaysay.coursetable.ui.theme.AppShapes
import com.jaysay.coursetable.ui.theme.Motion
import com.jaysay.coursetable.util.TimeUtils

@Composable
fun ScheduleOverviewBar(
    tableName: String,
    agenda: TodayAgenda,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onTableMenuClick: () -> Unit,
    onAddCourseClick: () -> Unit,
    onImportClick: () -> Unit,
    onLocateToday: () -> Unit,
    onAgendaClick: () -> Unit = {},
    onSettingsClick: () -> Unit,
    writesEnabled: Boolean = true,
    /** 浏览非今日日期时为 true：紧凑宽度下也在操作行直接展示“回到今天”。 */
    awayFromToday: Boolean = false
) {
    var searchVisible by remember { mutableStateOf(false) }
    var agendaVisible by remember { mutableStateOf(false) }
    var moreActionsVisible by remember { mutableStateOf(false) }
    val compactAgenda = agenda.compactText()
    val agendaSummaryDescription = stringResource(R.string.overview_agenda_summary_desc, agenda.accessibilityText())

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val compactActions = maxWidth < 430.dp
        val narrowWindow = maxWidth < 360.dp
        // 顶栏沿用 3.4.12 的 48dp 触控节奏；行尾 4dp padding 与左侧 16dp 视觉边距对齐。
        AnimatedContent(
            targetState = searchVisible,
            transitionSpec = {
                if (targetState) {
                    (fadeIn(Motion.eased(160)) + slideInHorizontally(Motion.interactive()) { it / 6 } +
                        scaleIn(Motion.interactive(), 0.96f, TransformOrigin(1f, 0.5f))) togetherWith
                        (fadeOut(Motion.exitEased(100)) + slideOutHorizontally(Motion.interactive()) { -it / 10 })
                } else {
                    (fadeIn(Motion.eased(160)) + slideInHorizontally(Motion.interactive()) { -it / 10 }) togetherWith
                        (fadeOut(Motion.exitEased(100)) + slideOutHorizontally(Motion.interactive()) { it / 6 })
                }
            },
            label = "overviewSearch"
        ) { searching ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (searching) {
                    // 展开即输入：搜索框出现的第一帧就持有焦点，无需二次点击。
                    val searchFocus = remember { FocusRequester() }
                    LaunchedEffect(Unit) { searchFocus.requestFocus() }
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier.weight(1f).focusRequester(searchFocus).testTag("course-search-input"),
                        placeholder = { Text(stringResource(R.string.overview_search_placeholder), maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = {
                            AnimatedVisibility(
                                visible = searchQuery.isNotEmpty(),
                                enter = fadeIn(Motion.eased(120)) + scaleIn(Motion.snappy(), 0.7f),
                                exit = fadeOut(Motion.exitEased(90)) + scaleOut(Motion.exitEased(90), 0.7f)
                            ) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Clear, stringResource(R.string.overview_clear_search))
                                }
                            }
                        },
                        singleLine = true
                    )
                    IconButton(onClick = { onSearchQueryChange(""); searchVisible = false }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.overview_close_search))
                    }
                } else {
                    val menuInteraction = remember { MutableInteractionSource() }
                    val summaryInteraction = remember { MutableInteractionSource() }
                    Column(Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.clip(AppShapes.small).pressScale(menuInteraction)
                                .clickable(interactionSource = menuInteraction, indication = null,
                                    enabled = writesEnabled, onClick = onTableMenuClick)
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                tableName,
                                // 标题按内容占位，箭头始终紧贴课表名称，避免与右侧按钮连成一片。
                                modifier = Modifier.weight(1f, fill = false),
                                style = if (narrowWindow) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Rounded.ArrowDropDown, stringResource(R.string.overview_switch_table), tint = MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.height(2.dp))
                        Box(
                            modifier = Modifier.fillMaxWidth().pressScale(summaryInteraction, 0.96f)
                                .clip(AppShapes.small).heightIn(min = 28.dp)
                                .clickable(interactionSource = summaryInteraction, indication = null) { agendaVisible = true }
                                .semantics { contentDescription = agendaSummaryDescription }
                                .testTag("today-agenda-summary")
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                compactAgenda,
                                style = if (narrowWindow) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = { searchVisible = true }, modifier = Modifier.size(48.dp).testTag("course-search-button")) {
                        Icon(Icons.Rounded.Search, stringResource(R.string.overview_search_course), tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onAddCourseClick, enabled = writesEnabled, modifier = Modifier.size(48.dp).testTag("add-course-button")) {
                        Icon(Icons.Rounded.AddCircleOutline, stringResource(R.string.overview_add_course), tint = MaterialTheme.colorScheme.primary)
                    }
                    // 浏览其他日期时，紧凑宽度的“回到今天”也直接可达，不再依赖更多菜单；
                    // 宽屏操作行本就常驻定位按钮，不重复添加。
                    if (compactActions) {
                        AnimatedVisibility(
                            visible = awayFromToday,
                            enter = fadeIn(Motion.eased(140)) + expandHorizontally(Motion.interactiveCriticallyDamped(), Alignment.End),
                            exit = fadeOut(Motion.exitEased(100)) + shrinkHorizontally(Motion.interactiveCriticallyDamped(), Alignment.End)
                        ) {
                            IconButton(onClick = onLocateToday, modifier = Modifier.size(48.dp).testTag("locate-today-button")) {
                                Icon(Icons.Rounded.MyLocation, stringResource(R.string.overview_locate_today), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Box {
                            IconButton(
                                onClick = { moreActionsVisible = true },
                                modifier = Modifier.size(48.dp).testTag("more-actions-button")
                            ) {
                                Icon(Icons.Rounded.MoreVert, stringResource(R.string.overview_more_actions), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            AppDropdownMenu(
                                expanded = moreActionsVisible,
                                transformOrigin = TransformOrigin(1f, 0f),
                                onDismissRequest = { moreActionsVisible = false },
                                shape = AppShapes.medium,
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp,
                                shadowElevation = 12.dp,
                                border = BorderStroke(
                                    0.75.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
                                )
                            ) {
                                // 当前周保持安静；离开今天时定位按钮已经在操作行出现。
                                AppDropdownMenuItem(
                                    text = { Text(stringResource(R.string.overview_agenda_list)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, null) },
                                    onClick = { moreActionsVisible = false; onAgendaClick() }
                                )
                                AppDropdownMenuItem(
                                    text = { Text(stringResource(R.string.overview_import_table)) },
                                    leadingIcon = { Icon(Icons.Rounded.FileOpen, null) },
                                    onClick = { moreActionsVisible = false; onImportClick() },
                                    enabled = writesEnabled,
                                    modifier = Modifier.testTag("import-course-menu-item")
                                )
                                AppDropdownMenuItem(
                                    text = { Text(stringResource(R.string.overview_settings)) },
                                    leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                                    onClick = { moreActionsVisible = false; onSettingsClick() }
                                )
                            }
                        }
                    } else {
                        IconButton(onClick = onAgendaClick, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, stringResource(R.string.overview_agenda_list), tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(
                            onClick = onLocateToday,
                            modifier = Modifier.size(48.dp).testTag("locate-today-button")
                        ) {
                            Icon(Icons.Rounded.MyLocation, stringResource(R.string.overview_locate_today), tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = onImportClick, enabled = writesEnabled, modifier = Modifier.size(48.dp).testTag("import-course-button")) {
                            Icon(Icons.Rounded.FileOpen, stringResource(R.string.overview_import_table), tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = onSettingsClick, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.Settings, stringResource(R.string.overview_settings), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (agendaVisible) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val dismiss = rememberSheetDismiss(sheetState)
        ModalBottomSheet(
            onDismissRequest = { agendaVisible = false },
            sheetState = sheetState,
            shape = AppShapes.sheet,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                    .padding(horizontal = AppSpacing.screenH).padding(bottom = AppSpacing.xl)
            ) {
                Text(
                    stringResource(R.string.overview_dialog_today_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(14.dp))
                Text(agenda.accessibilityText(), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(22.dp))
                TextButton(onClick = { dismiss { agendaVisible = false } }, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.overview_dialog_got_it))
                }
            }
        }
    }
}

@Composable
fun ReadOnlyRecoveryBanner(message: String, onRecoveryClick: () -> Unit) {
    val bannerDescription = stringResource(R.string.overview_readonly_banner_desc)
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onRecoveryClick,
        interactionSource = interaction,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .pressScale(interaction)
            .testTag("read-only-recovery-banner")
            .semantics { contentDescription = bannerDescription },
        shape = AppShapes.input,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.WarningAmber, null)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.overview_readonly_banner_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.overview_readonly_banner_message), style = MaterialTheme.typography.bodySmall)
                Text(message, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun TodayAgenda.compactText(): String = when (phase) {
    TodayAgendaPhase.OUTSIDE_SEMESTER -> stringResource(R.string.overview_compact_outside_semester)
    TodayAgendaPhase.NO_COURSES -> stringResource(R.string.overview_compact_no_courses)
    TodayAgendaPhase.BEFORE_FIRST -> stringResource(R.string.overview_compact_next_class, next?.course?.courseName.orEmpty(), next?.startMinute.asTime())
    TodayAgendaPhase.IN_CLASS -> stringResource(R.string.overview_compact_in_class, current?.course?.courseName.orEmpty(), current?.endMinute.asTime())
    TodayAgendaPhase.BETWEEN_CLASSES -> stringResource(R.string.overview_compact_break, next?.course?.courseName.orEmpty(), next?.startMinute.asTime())
    TodayAgendaPhase.FINISHED -> stringResource(R.string.overview_compact_finished)
    TodayAgendaPhase.INVALID_TIME -> stringResource(R.string.overview_compact_invalid_time)
}

@Composable
private fun TodayAgenda.accessibilityText(): String {
    val slot = current ?: next
    val detail = if (slot != null) slot.fullText() else ""
    val remainder = if (remainingCount > 0) stringResource(R.string.overview_a11y_remaining, remainingCount) else ""
    val invalid = if (invalidCourseCount > 0) stringResource(R.string.overview_a11y_invalid_extra, invalidCourseCount) else ""
    return when (phase) {
        TodayAgendaPhase.OUTSIDE_SEMESTER -> stringResource(R.string.overview_a11y_outside_semester)
        TodayAgendaPhase.NO_COURSES -> stringResource(R.string.overview_a11y_no_courses, week ?: 0)
        TodayAgendaPhase.BEFORE_FIRST -> stringResource(R.string.overview_a11y_next_class, detail, remainder, invalid)
        TodayAgendaPhase.IN_CLASS -> stringResource(R.string.overview_a11y_in_class, detail, remainder, invalid)
        TodayAgendaPhase.BETWEEN_CLASSES -> stringResource(R.string.overview_a11y_break, detail, remainder, invalid)
        TodayAgendaPhase.FINISHED -> stringResource(R.string.overview_a11y_finished, invalid)
        TodayAgendaPhase.INVALID_TIME -> stringResource(R.string.overview_a11y_invalid_time)
    }
}

@Composable
private fun AgendaCourseSlot.fullText(): String {
    val teacherText = stringResource(R.string.overview_a11y_teacher, course.teacher)
    val classroomText = stringResource(R.string.overview_a11y_classroom, course.classroom)
    val timeText = stringResource(R.string.overview_a11y_time_range, startMinute.asTime(), endMinute.asTime())
    return buildString {
        append(course.courseName)
        if (course.teacher.isNotBlank()) append(teacherText)
        if (course.classroom.isNotBlank()) append(classroomText)
        append(timeText)
    }
}

private fun Int?.asTime(): String = this?.let { TimeUtils.formatMinuteOfDay(it) }.orEmpty()
