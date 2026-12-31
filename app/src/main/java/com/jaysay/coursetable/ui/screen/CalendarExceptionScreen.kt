package com.jaysay.coursetable.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.model.ScheduleDateException
import com.jaysay.coursetable.data.model.ScheduleDateResolver
import com.jaysay.coursetable.data.model.ScheduleExceptionType
import com.jaysay.coursetable.data.repository.TableData
import com.jaysay.coursetable.ui.components.AppAlertDialog as AlertDialog
import com.jaysay.coursetable.ui.components.AppDropdownMenu as DropdownMenu
import com.jaysay.coursetable.ui.components.AppDropdownMenuItem as DropdownMenuItem
import com.jaysay.coursetable.ui.components.AppFilterChip as FilterChip
import com.jaysay.coursetable.ui.components.AppHairlineDivider
import com.jaysay.coursetable.ui.components.AppIconButton as IconButton
import com.jaysay.coursetable.ui.components.AppOutlinedButton as OutlinedButton
import com.jaysay.coursetable.ui.components.AppPanel
import com.jaysay.coursetable.ui.components.AppSectionHeader
import com.jaysay.coursetable.ui.components.AppTextButton as TextButton
import com.jaysay.coursetable.ui.components.AppTextField as OutlinedTextField
import com.jaysay.coursetable.ui.components.AppTopBar
import com.jaysay.coursetable.ui.theme.AppShapes
import com.jaysay.coursetable.ui.theme.AppSizes
import com.jaysay.coursetable.ui.theme.AppSpacing
import com.jaysay.coursetable.ui.theme.Motion
import com.jaysay.coursetable.ui.theme.pressScale
import com.jaysay.coursetable.util.TimeUtils
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarExceptionScreen(
    tableData: TableData,
    onUpdate: (TableData) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var table by remember(tableData) { mutableStateOf(tableData) }
    var showDateArrangementDialog by remember { mutableStateOf(false) }
    var editingDateArrangement by remember { mutableStateOf<ScheduleDateException?>(null) }
    var editingWeekLabel by remember { mutableStateOf<Pair<Int, String>?>(null) }

    fun save(next: TableData) {
        val normalized = next.copy(
            excludedWeeks = next.excludedWeeks.filter { it in 1..next.totalWeeks }.distinct().sorted(),
            dateExceptions = ScheduleDateResolver.normalize(next.dateExceptions),
            weekLabels = next.weekLabels.filterKeys { it in 1..next.totalWeeks }
                .mapValues { it.value.trim().take(30) }
                .filterValues(String::isNotEmpty)
        )
        table = normalized
        onUpdate(normalized)
    }

    if (showDateArrangementDialog) {
        DateArrangementDialog(
            courses = table.courses,
            initial = editingDateArrangement,
            onDismiss = {
                showDateArrangementDialog = false
                editingDateArrangement = null
            },
            onSave = { item ->
                val updated = if (editingDateArrangement == null) {
                    table.dateExceptions + item
                } else {
                    table.dateExceptions.map { existing -> if (existing.id == item.id) item else existing }
                }
                save(table.copy(dateExceptions = updated))
                showDateArrangementDialog = false
                editingDateArrangement = null
            }
        )
    }
    editingWeekLabel?.let { initial ->
        WeekLabelDialog(
            totalWeeks = table.totalWeeks,
            initialWeek = initial.first,
            initialLabel = initial.second,
            onDismiss = { editingWeekLabel = null },
            onSave = { week, label ->
                val labels = table.weekLabels - initial.first + (week to label)
                save(table.copy(weekLabels = labels))
                editingWeekLabel = null
            }
        )
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.calendar_title),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.calendar_back))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).testTag("academic-calendar-screen"),
            contentPadding = PaddingValues(AppSpacing.screenH, AppSpacing.lg, AppSpacing.screenH, 32.dp),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg)
        ) {
            item {
                SuspendedWeeksPanel(table) { week ->
                    val selected = table.excludedWeeks.toSet()
                    save(
                        table.copy(
                            excludedWeeks = if (week in selected) (selected - week).sorted()
                            else (selected + week).sorted()
                        )
                    )
                }
            }
            item {
                WeekLabelsPanel(
                    labels = table.weekLabels,
                    onAdd = { editingWeekLabel = 1 to "" },
                    onEdit = { week, label -> editingWeekLabel = week to label },
                    onDelete = { week -> save(table.copy(weekLabels = table.weekLabels - week)) }
                )
            }
            item {
                DateArrangementsPanel(
                    exceptions = table.dateExceptions,
                    courses = table.courses,
                    semesterStart = table.semesterStart,
                    onAdd = {
                        editingDateArrangement = null
                        showDateArrangementDialog = true
                    },
                    onEdit = { item ->
                        editingDateArrangement = item
                        showDateArrangementDialog = true
                    },
                    onDelete = { id ->
                        save(table.copy(dateExceptions = table.dateExceptions.filterNot { it.id == id }))
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuspendedWeeksPanel(table: TableData, onToggle: (Int) -> Unit) {
    AppSectionHeader(stringResource(R.string.calendar_suspended_title))
    AppPanel {
        Column(Modifier.padding(AppSpacing.cardInner)) {
            ExcludedWeeksGrid(
                totalWeeks = table.totalWeeks,
                excludedWeeks = table.excludedWeeks,
                onToggle = onToggle
            )
            Spacer(Modifier.height(AppSpacing.sm))
            Text(
                if (table.excludedWeeks.isEmpty()) stringResource(R.string.calendar_suspended_empty)
                else stringResource(R.string.calendar_suspended_selected, TimeUtils.formatWeeks(table.excludedWeeks)),
                color = if (table.excludedWeeks.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (table.excludedWeeks.isEmpty()) FontWeight.Normal else FontWeight.Medium
            )
        }
    }
}

/**
 * 停课周网格：等宽单元格按行排布，列数只由可用宽度决定（同一宽度下恒定，不随重组或滚动跳动）。
 * 每格宽度始终不小于 AppSizes.compactControl（44dp），因此点击区域不会被压缩；
 * 行高用 heightIn 下限控制，字号放大时单元格只增高、只换行，绝不裁切周次数字。
 */
@Composable
private fun ExcludedWeeksGrid(
    totalWeeks: Int,
    excludedWeeks: List<Int>,
    onToggle: (Int) -> Unit
) {
    val gap = AppSpacing.sm
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("excluded-weeks-list")) {
        val columns = ((maxWidth + gap) / (AppSizes.compactControl + gap)).toInt().coerceIn(1, 7)
        val excluded = remember(excludedWeeks) { excludedWeeks.toSet() }
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            (1..totalWeeks).chunked(columns).forEach { rowWeeks ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    rowWeeks.forEach { week ->
                        ExcludedWeekCell(
                            week = week,
                            selected = week in excluded,
                            onClick = { onToggle(week) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    // 末行不足整列时补等宽占位，保证每行的列轨道完全对齐，不会把最后几格拉宽。
                    repeat(columns - rowWeeks.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun ExcludedWeekCell(
    week: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val source = remember { MutableInteractionSource() }
    val fill by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = Motion.eased(Motion.DURATION_SHORT),
        label = "excludedWeekFill"
    )
    Box(
        modifier = modifier
            .heightIn(min = AppSizes.compactControl)
            .pressScale(source)
            .clip(AppShapes.small)
            .background(fill)
            .testTag("excluded-week-$week")
            .selectable(selected = selected, interactionSource = source, indication = null,
                enabled = true, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$week",
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xs)
        )
    }
}

@Composable
private fun WeekLabelsPanel(
    labels: Map<Int, String>,
    onAdd: () -> Unit,
    onEdit: (Int, String) -> Unit,
    onDelete: (Int) -> Unit
) {
    AppSectionHeader(stringResource(R.string.calendar_week_label)) {
        CalendarAddButton("add-week-label", onAdd)
    }
    AppPanel {
        Column(Modifier.padding(start = AppSpacing.cardInner, end = 10.dp, top = 4.dp, bottom = 4.dp)) {
            if (labels.isEmpty()) {
                Text(
                    stringResource(R.string.calendar_labels_empty),
                    modifier = Modifier.padding(vertical = AppSpacing.md),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                labels.toSortedMap().entries.forEachIndexed { index, (week, label) ->
                    if (index > 0) AppHairlineDivider()
                    val interaction = remember { MutableInteractionSource() }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .pressScale(interaction, 0.97f)
                            .clickable(interactionSource = interaction, indication = null) { onEdit(week, label) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.calendar_week_label_short, week),
                            modifier = Modifier.widthIn(min = 60.dp),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(Modifier.width(AppSpacing.sm))
                        Text(label, modifier = Modifier.weight(1f).padding(vertical = AppSpacing.md))
                        IconButton(onClick = { onDelete(week) }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Delete, stringResource(R.string.calendar_delete_week_label))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DateArrangementsPanel(
    exceptions: List<ScheduleDateException>,
    courses: List<Course>,
    semesterStart: String,
    onAdd: () -> Unit,
    onEdit: (ScheduleDateException) -> Unit,
    onDelete: (String) -> Unit
) {
    AppSectionHeader(stringResource(R.string.calendar_dates_title)) {
        CalendarAddButton("add-date-arrangement", onAdd)
    }
    AppPanel {
        Column(Modifier.padding(start = AppSpacing.cardInner, end = 10.dp, top = 4.dp, bottom = 4.dp)) {
            if (exceptions.isEmpty()) {
                Text(
                    stringResource(R.string.calendar_empty),
                    modifier = Modifier.padding(vertical = AppSpacing.md),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                exceptions.sortedBy(ScheduleDateException::date).forEachIndexed { index, item ->
                    if (index > 0) AppHairlineDivider()
                    DateArrangementRow(item, courses, semesterStart, onEdit, onDelete)
                }
            }
        }
    }
}

@Composable
private fun DateArrangementRow(
    item: ScheduleDateException,
    courses: List<Course>,
    semesterStart: String,
    onEdit: (ScheduleDateException) -> Unit,
    onDelete: (String) -> Unit
) {
    val date = remember(item.date) { runCatching { LocalDate.parse(item.date) }.getOrNull() }
    val datePatternDay = stringResource(R.string.calendar_date_pattern_day)
    val dayFormatter = remember(datePatternDay) { DateTimeFormatter.ofPattern(datePatternDay, Locale.CHINA) }
    val dateText = remember(date, dayFormatter, item.date) { date?.format(dayFormatter) ?: item.date }
    val week = date?.let { parsed -> TimeUtils.semesterWeekOf(semesterStart, parsed) }
    val courseName = when (item.type) {
        ScheduleExceptionType.DAY_OFF -> null
        ScheduleExceptionType.COURSE_CANCELLED -> courses.firstOrNull { it.seriesKey == item.courseSeriesKey }?.courseName
        ScheduleExceptionType.MAKEUP -> item.makeupCourse?.courseName
    }
    val typeLabel = item.type.label()
    val typeColor = if (item.type == ScheduleExceptionType.MAKEUP) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.error
    val weekLabel = week?.let { stringResource(R.string.calendar_week_label_short, it) }
    val detail = listOfNotNull(courseName, item.title).filter { it.isNotBlank() && it != typeLabel }
        .distinct().joinToString(" · ")
    val editDescription = stringResource(R.string.calendar_edit_date_exception_action)
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .pressScale(interaction, 0.97f)
            .testTag("edit-date-arrangement-${item.id}")
            .semantics { contentDescription = editDescription }
            .clickable(interactionSource = interaction, indication = null) { onEdit(item) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(dateText) }
                    if (weekLabel != null) append(" · $weekLabel")
                    append(" · ")
                    withStyle(SpanStyle(color = typeColor)) { append(typeLabel) }
                },
                style = MaterialTheme.typography.bodyMedium
            )
            if (detail.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        IconButton(onClick = { onDelete(item.id) }, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.Delete, stringResource(R.string.calendar_delete_date_exception))
        }
    }
}

@Composable
private fun CalendarAddButton(tag: String, onAdd: () -> Unit) {
    TextButton(
        onClick = onAdd,
        modifier = Modifier.testTag(tag).height(36.dp),
        contentPadding = PaddingValues(horizontal = 4.dp)
    ) {
        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(3.dp))
        Text(stringResource(R.string.calendar_add))
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DateArrangementDialog(
    courses: List<Course>,
    initial: ScheduleDateException?,
    onDismiss: () -> Unit,
    onSave: (ScheduleDateException) -> Unit
) {
    val fullDatePattern = stringResource(R.string.calendar_date_pattern_full)
    val initialDate = remember(initial?.id, initial?.date) {
        initial?.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
    }
    val initialCourse = remember(initial?.id, courses) {
        initial?.makeupCourse
            ?: courses.firstOrNull { it.seriesKey == initial?.courseSeriesKey }
            ?: courses.firstOrNull()
    }
    var date by remember(initial?.id) { mutableStateOf(initialDate) }
    var type by remember(initial?.id) { mutableStateOf(initial?.type ?: ScheduleExceptionType.DAY_OFF) }
    var course by remember(initial?.id) { mutableStateOf(initialCourse) }
    var title by remember(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var courseMenu by remember(initial?.id) { mutableStateOf(false) }
    var showDatePicker by remember(initial?.id) { mutableStateOf(false) }
    val valid = type == ScheduleExceptionType.DAY_OFF || course != null

    if (showDatePicker) {
        com.jaysay.coursetable.ui.components.AppDatePickerSheet(
            initialDate = date,
            title = stringResource(R.string.calendar_dates_title),
            confirmLabel = stringResource(R.string.settings_confirm),
            cancelLabel = stringResource(R.string.calendar_cancel),
            onDismiss = { showDatePicker = false },
            onConfirm = { date = it }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initial == null) R.string.calendar_add_date_exception
                    else R.string.calendar_edit_date_exception
                )
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val fullDateFormatter = remember(fullDatePattern) { DateTimeFormatter.ofPattern(fullDatePattern, Locale.CHINA) }
                OutlinedButton(
                    onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    Text(date.format(fullDateFormatter), Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Rounded.CalendarMonth, null)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    ScheduleExceptionType.entries.forEach { value ->
                        FilterChip(
                            selected = type == value,
                            onClick = { type = value },
                            label = { Text(value.label()) }
                        )
                    }
                }
                AnimatedVisibility(
                    visible = type != ScheduleExceptionType.DAY_OFF,
                    enter = expandVertically(Motion.interactiveCriticallyDamped()) + fadeIn(Motion.eased(160)),
                    exit = shrinkVertically(Motion.interactiveCriticallyDamped()) + fadeOut(Motion.exitEased(110))
                ) {
                    Box {
                        OutlinedButton(
                            onClick = { courseMenu = true }, modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp)
                        ) {
                            Text(course?.courseName ?: stringResource(R.string.calendar_select_course), Modifier.weight(1f))
                            Icon(Icons.Rounded.ChevronRight, null)
                        }
                        DropdownMenu(
                            expanded = courseMenu,
                            onDismissRequest = { courseMenu = false },
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        ) {
                            courses.distinctBy(Course::seriesKey).forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.courseName) },
                                    onClick = { course = item; courseMenu = false }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    label = { Text(stringResource(R.string.calendar_remark_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("date-arrangement-title-input")
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                val selected = course
                onSave(
                    ScheduleDateException(
                        id = initial?.id ?: java.util.UUID.randomUUID().toString(),
                        date = date.toString(),
                        type = type,
                        courseSeriesKey = selected?.seriesKey.takeIf { type != ScheduleExceptionType.DAY_OFF },
                        makeupCourse = selected?.takeIf { type == ScheduleExceptionType.MAKEUP },
                        title = title
                    )
                )
            }) { Text(stringResource(R.string.calendar_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.calendar_cancel)) }
        }
    )
}

@Composable
private fun WeekLabelDialog(
    totalWeeks: Int,
    initialWeek: Int,
    initialLabel: String,
    onDismiss: () -> Unit,
    onSave: (Int, String) -> Unit
) {
    var week by remember { mutableStateOf(initialWeek.coerceIn(1, totalWeeks)) }
    var label by remember { mutableStateOf(initialLabel) }
    var weekMenu by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initialLabel.isBlank()) stringResource(R.string.calendar_add_week_label)
                else stringResource(R.string.calendar_edit_week_label)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box {
                    OutlinedButton(
                        onClick = { weekMenu = true }, modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp)
                    ) {
                        Text(stringResource(R.string.settings_week_number, week), Modifier.weight(1f))
                        Icon(Icons.Rounded.ChevronRight, null)
                    }
                    DropdownMenu(
                        expanded = weekMenu,
                        transformOrigin = TransformOrigin(0.5f, 0f),
                        onDismissRequest = { weekMenu = false },
                        modifier = Modifier.heightIn(max = 320.dp)
                    ) {
                        (1..totalWeeks).forEach { item ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings_week_number, item)) },
                                onClick = { week = item; weekMenu = false }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(30) },
                    label = { Text(stringResource(R.string.calendar_label_example)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(enabled = label.isNotBlank(), onClick = { onSave(week, label.trim()) }) {
                Text(stringResource(R.string.calendar_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.calendar_cancel)) }
        }
    )
}

@Composable
private fun ScheduleExceptionType.label(): String = when (this) {
    ScheduleExceptionType.DAY_OFF -> stringResource(R.string.calendar_type_day_off)
    ScheduleExceptionType.COURSE_CANCELLED -> stringResource(R.string.calendar_type_course_cancelled)
    ScheduleExceptionType.MAKEUP -> stringResource(R.string.calendar_makeup)
}
