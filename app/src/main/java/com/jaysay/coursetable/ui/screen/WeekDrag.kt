package com.jaysay.coursetable.ui.screen

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.model.ResolvedDateCourse
import com.jaysay.coursetable.util.TimeUtils
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

internal data class DayColumn(val day: Int, val left: Float, val right: Float)

internal data class MoveSlot(val day: Int, val start: Int, val end: Int, val bounds: Rect) {
    fun move(course: Course): Course? {
        if (course.dayOfWeek == day && course.startPeriod == start && course.endPeriod == end) return null
        return course.withStableSeriesId().copy(dayOfWeek = day, startPeriod = start, endPeriod = end)
    }
}

internal fun resolveSlot(
    pointer: Offset, viewport: Rect, scroll: Float, columns: Collection<DayColumn>,
    tops: List<Float>, height: Float, span: Int
): MoveSlot? {
    if (!viewport.contains(pointer) || span < 1) return null
    val column = columns.firstOrNull { pointer.x >= it.left && pointer.x < it.right } ?: return null
    val contentY = pointer.y + scroll
    val index = tops.indexOfFirst { contentY >= it && contentY < it + height }
    if (index < 0 || span > tops.size - index) return null
    return MoveSlot(column.day, index + 1, index + span,
        Rect(column.left, tops[index], column.right, tops[index + span - 1] + height))
}

internal fun moveBlockReason(readOnly: Boolean, makeup: Boolean): Int? = when {
    readOnly -> R.string.course_move_read_only
    makeup -> R.string.course_move_makeup
    else -> null
}

private data class DragPreview(val course: Course, val point: Offset, val visible: Rect, val slot: MoveSlot?)

internal class GridGeometry {
    var grid: LayoutCoordinates? = null
    val columns = mutableMapOf<Int, DayColumn>()

    fun visibleArea(): Rect? {
        val layout = grid?.takeIf { it.isAttached } ?: return null
        val window = layout.boundsInWindow()
        return Rect(layout.windowToLocal(window.topLeft), layout.windowToLocal(window.bottomRight))
    }

    fun recordColumn(day: Int, coordinates: LayoutCoordinates) {
        val left = coordinates.positionInParent().x
        columns[day] = DayColumn(day, left, left + coordinates.size.width)
    }
}

internal class WeekDrag(private val readOnly: Boolean, private val onMove: (Course) -> Unit) {
    private var preview by mutableStateOf<DragPreview?>(null)
    private var hint by mutableStateOf<Pair<Int, Float>?>(null)
    private var lastLongPressEndedAt = 0L
    val active by derivedStateOf { preview != null }

    fun shouldSuppressClick(): Boolean =
        active || (SystemClock.uptimeMillis() - lastLongPressEndedAt) < 220L

    @Composable
    fun Modifier.cardInput(entry: ResolvedDateCourse, offsets: List<Dp>, cellHeight: Dp, geometry: GridGeometry): Modifier {
        val view = LocalView.current
        val density = LocalDensity.current
        val course = entry.course
        val reason = moveBlockReason(readOnly, entry.isMakeup)
        val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
        return onGloballyPositioned { coordinates.value = it }
            .pointerInput(this@WeekDrag, entry, density, offsets, cellHeight, geometry) {
                val tops = offsets.dropLast(1).map { it.roundToPx().toFloat() }
                val height = cellHeight.roundToPx().toFloat()
                var origin: Offset? = null
                fun update(position: Offset) {
                    val layout = geometry.grid?.takeIf { it.isAttached } ?: return
                    val card = coordinates.value?.takeIf { it.isAttached } ?: return
                    val point = layout.localPositionOf(card, position)
                    val visible = geometry.visibleArea() ?: return
                    val scroll = visible.top
                    val viewport = visible.translate(0f, -scroll)
                    val start = origin ?: point.also { origin = it }
                    val slot = if ((point - start).getDistance() < viewConfiguration.touchSlop) {
                        val column = geometry.columns[course.dayOfWeek] ?: return
                        val top = tops.getOrNull(course.startPeriod - 1) ?: return
                        val bottom = tops.getOrNull(course.endPeriod - 1) ?: return
                        MoveSlot(column.day, course.startPeriod, course.endPeriod, Rect(column.left, top, column.right, bottom + height))
                    } else resolveSlot(point - Offset(0f, scroll), viewport, scroll,
                        geometry.columns.values, tops, height, course.periodSpan)
                    preview = DragPreview(course, point, visible, slot)
                }
                fun finish(save: Boolean) {
                    if (origin == null) return
                    lastLongPressEndedAt = SystemClock.uptimeMillis()
                    val dropped = preview
                    preview = null
                    origin = null
                    if (save && dropped != null && dropped.visible == geometry.visibleArea()) {
                        dropped.slot?.move(course)?.let(onMove)
                    }
                }
                try {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { position ->
                            lastLongPressEndedAt = SystemClock.uptimeMillis()
                            if (reason != null) {
                                geometry.visibleArea()?.let { hint = reason to it.top }
                            } else if (!active) {
                                hint = null
                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                update(position)
                            }
                        },
                        onDrag = { change, _ ->
                            if (origin != null) {
                                change.consume()
                                update(change.position)
                            }
                        },
                        onDragCancel = { finish(false) },
                        onDragEnd = { finish(true) }
                    )
                } finally {
                    finish(false)
                }
            }
    }

    @Composable
    fun Overlay() {
        hint?.let { (message, top) ->
            LaunchedEffect(message, top) {
                delay(3500)
                hint = null
            }
            Snackbar(Modifier.offset { IntOffset(0, top.roundToInt()) }.padding(8.dp)) {
                Text(stringResource(message))
            }
        }
        val drag = preview ?: return
        val slot = drag.slot
        val colors = MaterialTheme.colorScheme
        val density = LocalDensity.current
        val shape = MaterialTheme.shapes.small
        if (slot != null) with(density) {
            Box(Modifier.offset { IntOffset(slot.bounds.left.roundToInt(), slot.bounds.top.roundToInt()) }
                .size(slot.bounds.width.toDp(), slot.bounds.height.toDp())
                .background(colors.primary.copy(alpha = 0.18f), shape).border(3.dp, colors.primary, shape)
                .testTag("move-slot-${slot.day}-${slot.start}-${slot.end}"))
        }
        val target = if (slot == null) stringResource(R.string.course_move_invalid) else
            stringResource(R.string.course_move_target, TimeUtils.getDayName(slot.day), slot.start, slot.end)
        val visible = drag.visible
        Column(Modifier.offset {
            val width = 196.dp.toPx().coerceAtMost(visible.width)
            val top = if (drag.point.y - visible.top > 110.dp.toPx()) drag.point.y - 104.dp.toPx()
                else drag.point.y + 16.dp.toPx()
            IntOffset((drag.point.x - width / 2).coerceIn(visible.left, maxOf(visible.left, visible.right - width)).roundToInt(),
                top.coerceIn(visible.top, maxOf(visible.top, visible.bottom - 88.dp.toPx())).roundToInt())
        }.width(196.dp).background(colors.inverseSurface, shape).padding(10.dp).testTag("move-preview")) {
            Text(drag.course.courseName, color = colors.inverseOnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(target, color = colors.inverseOnSurface, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun MoveScopeDialog(course: Course, week: Int, onDismiss: () -> Unit, onConfirm: (CourseEditScope) -> Unit) {
    var scope by remember(course, week) { mutableStateOf(CourseEditScope.CURRENT_WEEK) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.course_move_title, course.courseName), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.course_move_target, TimeUtils.getDayName(course.dayOfWeek), course.startPeriod, course.endPeriod))
                CourseEditScope.entries.forEach { option ->
                    val label = when (option) {
                        CourseEditScope.CURRENT_WEEK -> stringResource(R.string.course_move_current, week)
                        CourseEditScope.FROM_CURRENT_WEEK -> stringResource(R.string.course_move_onward, week)
                        CourseEditScope.ALL_WEEKS -> stringResource(R.string.course_move_all)
                    }
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(scope == option, role = Role.RadioButton) {
                        scope = option
                    }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = scope == option, onClick = null)
                        Text(label, Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(scope) }) { Text(stringResource(R.string.edit_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_button_cancel)) } })
}
