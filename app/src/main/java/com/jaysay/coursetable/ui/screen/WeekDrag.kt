package com.jaysay.coursetable.ui.screen

import android.view.HapticFeedbackConstants
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.ui.theme.AppShapes
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.foundation.shape.CircleShape
import kotlin.math.abs
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
    fun move(course: Course, crossWeek: Boolean = false): Course? {
        if (!crossWeek && course.dayOfWeek == day && course.startPeriod == start && course.endPeriod == end) return null
        return course.withStableSeriesId().copy(dayOfWeek = day, startPeriod = start, endPeriod = end)
    }
}

internal enum class ArmedRegion { TOP, BOTTOM, BODY, OUTSIDE }

internal fun hitArmedRegion(p: Offset, card: Rect, topY: Float, bottomY: Float, density: Float): ArmedRegion {
    if (abs(p.x - card.center.x) <= maxOf(card.width / 2, 26 * density)) {
        val inner = minOf(20 * density, card.height * .24f)
        val top = p.y in (topY - 24 * density)..(topY + inner)
        val bottom = p.y in (bottomY - inner)..(bottomY + 24 * density)
        if (top && (!bottom || p.y <= (topY + bottomY) / 2)) return ArmedRegion.TOP
        if (bottom) return ArmedRegion.BOTTOM
    }
    return if (card.contains(p)) ArmedRegion.BODY else ArmedRegion.OUTSIDE
}

private suspend fun AwaitPointerEventScope.consumeUntilReleased() {
    do {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        event.changes.forEach { it.consume() }
    } while (event.changes.any { it.pressed })
}

internal fun resolveSlot(
    pointer: Offset, viewport: Rect, scroll: Float, columns: Collection<DayColumn>,
    tops: List<Float>, height: Float, span: Int
): MoveSlot? {
    if (span !in 1..tops.size || columns.isEmpty() ||
        pointer.x !in viewport.left..viewport.right ||
        pointer.y !in viewport.top - height / 4..viewport.bottom + height / 4 ||
        pointer.x !in columns.minOf { it.left }..columns.maxOf { it.right }) return null
    val column = columns.firstOrNull { pointer.x > it.left && pointer.x < it.right }
        ?: columns.minBy { abs(pointer.x - (it.left + it.right) / 2) }
    val index = (0..tops.size - span).minBy { abs(tops[it] - (pointer.y + scroll)) }
    return MoveSlot(column.day, index + 1, index + span,
        Rect(column.left, tops[index], column.right, tops[index + span - 1] + height))
}

internal fun moveBlockReason(readOnly: Boolean, makeup: Boolean): Int? = when {
    readOnly -> R.string.course_move_read_only
    makeup -> R.string.course_move_makeup
    else -> null
}

internal fun edgeDirection(p: Offset, area: Rect, band: Float, week: Int, total: Int) = when {
    !area.contains(p) -> 0
    p.x < area.left + band && week > 1 -> -1
    p.x >= area.right - band && week < total -> 1
    else -> 0
}

internal class GridGeometry {
    // 仅在真实拖拽期间追踪坐标变化：普通翻页/滚动时不做 positionInRoot() 或写 MutableState，
    // 消除每帧 3 页网格触发无谓状态变更和布局重算。
    private var latestGrid: LayoutCoordinates? = null
    private var lastRootPos = Offset.Zero
    private var trackingVersion by mutableIntStateOf(0)
    private var trackPosition = false

    val grid: LayoutCoordinates?
        get() {
            if (trackPosition) trackingVersion
            return latestGrid
        }

    fun recordGrid(coordinates: LayoutCoordinates, trackChanges: Boolean = false) {
        latestGrid = coordinates
        trackPosition = trackChanges
        if (trackChanges) {
            val pos = coordinates.positionInRoot()
            if (pos != lastRootPos) {
                lastRootPos = pos
                trackingVersion++
            }
        }
    }

    val columns = mutableMapOf<Int, DayColumn>()
    fun recordColumn(day: Int, coordinates: LayoutCoordinates) {
        val left = coordinates.positionInParent().x
        columns[day] = DayColumn(day, left, left + coordinates.size.width)
    }
}

internal data class DropGrid(val week: Int, val bounds: Rect, val columns: Collection<DayColumn>,
                             val visible: Rect = bounds)

internal fun resolveDrop(point: Offset, grids: List<DropGrid>, tops: List<Float>, height: Float, span: Int,
                         grabOffset: Offset = Offset.Zero, cardWidth: Float = 0f): Pair<Int, MoveSlot>? {
    val leftTop = point - grabOffset
    val cardCenterX = leftTop.x + cardWidth / 2
    return grids.firstNotNullOfOrNull { grid ->
        if (grid.columns.isEmpty()) return@firstNotNullOfOrNull null
        val left = maxOf(grid.visible.left, grid.bounds.left + grid.columns.minOf { it.left })
        val right = minOf(grid.visible.right, grid.bounds.left + grid.columns.maxOf { it.right })
        val probeX = when {
            cardCenterX in left..right -> cardCenterX
            point.x in left..right -> point.x
            else -> return@firstNotNullOfOrNull null
        }
        val slot = resolveSlot(Offset(probeX, point.y), grid.visible, -grabOffset.y - grid.bounds.top,
            grid.columns.map { DayColumn(it.day, it.left + grid.bounds.left, it.right + grid.bounds.left) },
            tops, height, span) ?: return@firstNotNullOfOrNull null
        grid.week to slot.copy(bounds = slot.bounds.translate(Offset(0f, grid.bounds.top)))
    }
}

internal fun resizeCourse(course: Course, top: Boolean, delta: Float, tops: List<Float>): Course? {
    if (course.startPeriod !in 1..course.endPeriod || course.endPeriod > tops.size) return null
    val range = if (top) 1..course.endPeriod else course.startPeriod..tops.size
    val target = tops[(if (top) course.startPeriod else course.endPeriod) - 1] + delta
    val period = range.minBy { abs(tops[it - 1] - target) }
    return MoveSlot(course.dayOfWeek, if (top) period else course.startPeriod,
        if (top) course.endPeriod else period, Rect.Zero).move(course)
}

private enum class GridSlot { PRIMARY, PREVIEW }

private data class CardInfo(val originWeek: Int, val entry: ResolvedDateCourse, val color: Color, val mode: ScheduleViewMode,
                            val custom: Boolean, val dark: Boolean, val width: Dp, val compact: Boolean)

internal class WeekDrag {
    private var readOnly = true
    private var source = 1
    private var total = 1
    private lateinit var onMove: (Course, Int, Int) -> Unit
    var canStartDrag: () -> Boolean = { true }
    private var session by mutableIntStateOf(0)

    fun sync(
        readOnly: Boolean,
        source: Int,
        total: Int,
        onMove: (Course, Int, Int) -> Unit
    ) {
        if (this.source != source && !active) week = source
        this.source = source
        this.total = total
        this.readOnly = readOnly
        this.onMove = onMove
    }

    // Unchanged layouts may never report their coordinates again.
    fun resetInteraction() {
        if (active || armed || tracking) session++
        selected = null
        held = null
        resized = null
        tracking = false
        moved = false
        auxiliary = false
        hint = null
        week = source
    }

    private var host by mutableStateOf<LayoutCoordinates?>(null)
    private val cards = LinkedHashMap<LayoutCoordinates, () -> CardInfo>()
    private val grids = mutableStateMapOf<GridSlot, Pair<Int, GridGeometry>>()
    private var held by mutableStateOf<CardInfo?>(null)
    private var selected by mutableStateOf<CardInfo?>(null)
    private var resized by mutableStateOf<Course?>(null)
    private var original = Rect.Zero
    private var grabOffset = Offset.Zero
    private var moved by mutableStateOf(false)
    private var auxiliary by mutableStateOf(false)
    private var point by mutableStateOf(Offset.Zero)
    private var hint by mutableStateOf<Int?>(null)
    var week by mutableIntStateOf(source)
        private set
    val active get() = held != null
    private var tops = emptyList<Float>()
    private var height = 0f
    private var band = 0f
    val armed get() = selected != null
    var tracking = false
        private set

    fun shouldSuppressClick() = active || selected != null

    @Composable
    fun RegisterGrid(preview: Boolean, week: Int, geometry: GridGeometry, offsets: List<Dp>, cellHeight: Dp) {
        val density = LocalDensity.current
        val slot = if (preview) GridSlot.PREVIEW else GridSlot.PRIMARY
        DisposableEffect(slot, week, geometry, offsets, cellHeight, density) {
            with(density) {
                tops = offsets.dropLast(1).map { it.roundToPx().toFloat() }
                height = cellHeight.roundToPx().toFloat()
                band = 12.dp.toPx()
            }
            grids[slot] = week to geometry
            onDispose { if (grids[slot]?.second === geometry) grids.remove(slot) }
        }
    }

    @Composable
    fun Modifier.cardInput(entry: ResolvedDateCourse, cardWeek: Int, color: Color, mode: ScheduleViewMode,
                           custom: Boolean, dark: Boolean, width: Dp, compact: Boolean): Modifier {
        val info = CardInfo(cardWeek, entry, color, mode, custom, dark, width, compact)
        val infoHolder = rememberUpdatedState(info)
        val ref = remember(this@WeekDrag) { arrayOfNulls<LayoutCoordinates>(1) }
        DisposableEffect(ref) {
            onDispose {
                ref[0]?.let(cards::remove)
            }
        }
        val activeInfo = held ?: selected
        val isGhost = activeInfo != null && cardWeek == activeInfo.originWeek && activeInfo == info
        val ghostModifier = if (isGhost) this.graphicsLayer { alpha = .26f } else this
        return ghostModifier.onGloballyPositioned {
            // 滑动期间同一张卡片复用同一 LayoutCoordinates，无需每帧 remove/put HashMap，也无需 SideEffect。
            if (ref[0] !== it) {
                ref[0]?.let(cards::remove)
                ref[0] = it
                cards[it] = { infoHolder.value }
            }
        }
    }

    fun stepWeek(direction: Int) {
        if (!tracking || selected == null || week + direction !in 1..total) return
        held = selected
        moved = true
        week += direction
    }

    private fun handleY(rect: Rect, top: Boolean, visible: Rect, inset: Float): Float {
        if (visible.height <= 2 * inset) return visible.center.y
        return (if (top) rect.top else rect.bottom).coerceIn(visible.top + inset, visible.bottom - inset)
    }

    private fun area(): Rect {
        val size = host?.takeIf { it.isAttached }?.size ?: return Rect.Zero
        return Rect(0f, 0f, size.width.toFloat(), size.height.toFloat())
    }
    private fun edge() = if (!moved || auxiliary) 0 else edgeDirection(point, area(), band, week, total)
    private fun drop(): Pair<Int, MoveSlot>? {
        val layout = host?.takeIf { it.isAttached } ?: return null
        val moving = held?.entry?.course ?: return null
        if (!moved) return null
        val visible = grids.mapNotNull { (slot, registration) ->
            val (w, geometry) = registration
            val expected = if (slot == GridSlot.PRIMARY) week else week + 1
            if (w != expected) return@mapNotNull null
            val grid = geometry.grid?.takeIf { it.isAttached } ?: return@mapNotNull null
            val viewport = layout.localBoundingBoxOf(grid)
            if (viewport.isEmpty) return@mapNotNull null
            DropGrid(w, layout.localBoundingBoxOf(grid, clipBounds = false), geometry.columns.values, viewport)
        }
        return resolveDrop(point, visible, tops, height, moving.periodSpan, grabOffset, original.width)
    }

    // Capture above the pager so removing the source card cannot cancel the gesture.
    @Composable
    fun Modifier.dragInput(): Modifier {
        val view = LocalView.current
        return onGloballyPositioned { host = it }.pointerInput(this@WeekDrag, session) {
            awaitEachGesture {
                val down = awaitFirstDown(false, PointerEventPass.Initial)
                val layout = host ?: return@awaitEachGesture
                val pending = selected
                val p = down.position
                if (pending == null) {
                    if (!canStartDrag()) return@awaitEachGesture
                    val hit = cards.entries.lastOrNull { (card, _) ->
                        card.isAttached && layout.localBoundingBoxOf(card).contains(p)
                    } ?: return@awaitEachGesture
                    val card = hit.key
                    awaitLongPressInInitial(down) ?: return@awaitEachGesture
                    if (!canStartDrag() || !card.isAttached || !layout.isAttached) return@awaitEachGesture
                    val currentInfo = cards[card]?.invoke() ?: return@awaitEachGesture
                    hint = moveBlockReason(readOnly, currentInfo.entry.isMakeup)
                    val course = currentInfo.entry.course
                    if (hint == null && course.startPeriod in 1..course.endPeriod && course.endPeriod <= tops.size) {
                        original = layout.localBoundingBoxOf(card, clipBounds = false)
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        selected = currentInfo
                    }
                    consumeUntilReleased()
                    return@awaitEachGesture
                }

                down.consume()
                val visible = area()
                val topY = handleY(original, true, visible, 14.dp.toPx())
                val bottomY = handleY(original, false, visible, 14.dp.toPx())
                val base = pending.entry.course
                when (val region = hitArmedRegion(p, original, topY, bottomY, density)) {
                    ArmedRegion.OUTSIDE -> {
                        consumeUntilReleased()
                        selected = null
                        return@awaitEachGesture
                    }
                    ArmedRegion.TOP, ArmedRegion.BOTTOM -> {
                        val top = region == ArmedRegion.TOP
                        try {
                            while (selected == pending) {
                                val finger = awaitPointerEvent(PointerEventPass.Initial).changes
                                    .firstOrNull { it.id == down.id } ?: break
                                if (finger.isConsumed || selected != pending) break
                                finger.consume()
                                val next = resizeCourse(base, top, finger.position.y - p.y, tops)
                                if (next != resized) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                resized = next
                                if (!finger.pressed) {
                                    if (next != null) {
                                        selected = null
                                        onMove(next, pending.originWeek, pending.originWeek)
                                    }
                                    break
                                }
                            }
                        } finally { resized = null }
                        return@awaitEachGesture
                    }
                    ArmedRegion.BODY -> Unit
                }
                grabOffset = p - original.topLeft
                point = p
                moved = false
                tracking = true
                val dragPointerId = down.id
                var auxPointerId: PointerId? = null
                var start = Offset.Zero
                var flipped = false
                try {
                    while (selected == pending) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == dragPointerId } ?: break
                        if (change.isConsumed || selected != pending) break
                        for (other in event.changes) {
                            if (other.id == dragPointerId) continue
                            other.consume()
                            if (auxPointerId == null && other.pressed) {
                                auxPointerId = other.id
                                auxiliary = true
                                start = other.position
                                flipped = false
                            }
                            if (other.id != auxPointerId) continue
                            val d = other.position - start
                            if (!flipped && abs(d.x) > 36.dp.toPx() && abs(d.x) > abs(d.y)) {
                                val before = week
                                stepWeek(if (d.x < 0) 1 else -1)
                                if (before != week) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                flipped = true
                            }
                            if (!other.pressed) {
                                auxPointerId = null
                                auxiliary = false
                            }
                        }
                        point = change.position
                        if (!moved && (point - p).getDistance() > viewConfiguration.touchSlop) {
                            moved = true
                            held = pending
                        }
                        change.consume()
                        if (change.pressed) continue
                        val target = drop()
                        if (target != null) {
                            target.second.move(base, target.first != pending.originWeek)?.let {
                                selected = null
                                onMove(it, pending.originWeek, target.first)
                            }
                        }
                        break
                    }
                } finally {
                    tracking = false
                    moved = false
                    held = null
                    auxiliary = false
                    week = source
                }
            }
        }
    }

    @Composable
    fun Overlay() {
        hint?.let { message ->
            LaunchedEffect(message) { delay(3500); hint = null }
            Snackbar(Modifier.padding(8.dp)) { Text(stringResource(message)) }
        }
        BackHandler(armed) { resetInteraction() }
        val info = held ?: selected ?: return
        val moving = resized ?: info.entry.course
        val view = LocalView.current
        val direction = if (active) edge() else 0
        LaunchedEffect(direction, moving) {
            if (direction == 0) return@LaunchedEffect
            delay(550)
            while (active && edge() == direction) {
                stepWeek(direction)
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                delay(750)
            }
        }
        val lifting = active && moved
        val destination = if (lifting) drop() else null
        val slot = destination?.second
        val colors = MaterialTheme.colorScheme
        val density = LocalDensity.current
        val shape = if (info.mode == ScheduleViewMode.WEEK) AppShapes.small else AppShapes.input
        if (slot != null) with(density) {
            Box(Modifier.offset { IntOffset(slot.bounds.left.roundToInt(), slot.bounds.top.roundToInt()) }
                .size(slot.bounds.width.toDp(), slot.bounds.height.toDp())
                .background(colors.primary.copy(alpha = 0.18f), shape).border(3.dp, colors.primary, shape)
                .testTag("move-slot-${slot.day}-${slot.start}-${slot.end}"))
        }
        val target = if (slot == null) stringResource(R.string.course_move_invalid) else
            stringResource(R.string.course_move_target, TimeUtils.getDayName(slot.day), slot.start, slot.end)
        val visible = area()
        if (direction != 0) {
            Box(Modifier.offset { IntOffset(if (direction < 0) 0 else visible.width.roundToInt() - 8.dp.roundToPx(), 0) }
                .width(8.dp).fillMaxHeight().background(colors.primary.copy(alpha = .45f)))
        }
        val base = info.entry.course
        val periods = 1..tops.size
        val rect = if (lifting) Rect(point - grabOffset, original.size)
        else if (active) original
        else if (moving.startPeriod !in periods || moving.endPeriod !in periods ||
            base.startPeriod !in periods || base.endPeriod !in periods) original
        else original.copy(
            top = original.top + (tops[moving.startPeriod - 1] - tops[base.startPeriod - 1]),
            bottom = original.bottom + (tops[moving.endPeriod - 1] - tops[base.endPeriod - 1]))
        with(density) {
            Box(Modifier.offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                .requiredSize(rect.width.toDp(), rect.height.toDp())
                .graphicsLayer {
                    scaleX = if (lifting) 1.04f else 1f
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(
                        grabOffset.x / original.width.coerceAtLeast(1f),
                        grabOffset.y / original.height.coerceAtLeast(1f)
                    )
                    shadowElevation = if (lifting) 10.dp.toPx() else 4.dp.toPx()
                    this.shape = shape
                }.testTag(if (lifting) "move-preview" else "resize-preview")) {
                CourseCard(moving, Modifier.fillMaxSize(),
                    Modifier, info.color, { false }, info.mode, info.custom, info.dark, info.width, info.compact,
                    "", false, true, false) {}
            }
            if (!lifting) {
                Box(Modifier.offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                    .requiredSize(rect.width.toDp(), rect.height.toDp())
                    .background(colors.primary.copy(alpha = 0.08f), shape)
                    .border(3.dp, colors.primary, shape))
            }
            if (!lifting) for (top in listOf(true, false)) {
                Box(Modifier.offset {
                    IntOffset((rect.center.x - 22.dp.toPx()).roundToInt(),
                        (handleY(rect, top, visible, 14.dp.toPx()) - 20.dp.toPx()).roundToInt())
                }.size(44.dp, 40.dp).testTag(if (top) "resize-handle-top" else "resize-handle-bottom"),
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size(34.dp, 14.dp).background(colors.primary, CircleShape)
                        .border(2.dp, colors.surface, CircleShape))
                }
            }
        }
        if (!lifting) {
            Column(Modifier.offset {
                val w = 184.dp.toPx()
                val y = if (rect.top >= 82.dp.toPx()) rect.top - 82.dp.toPx() else rect.bottom + 26.dp.toPx()
                IntOffset((rect.center.x - w / 2).coerceIn(0f, maxOf(0f, visible.width - w)).roundToInt(),
                    y.coerceIn(0f, maxOf(0f, visible.height - 56.dp.toPx())).roundToInt())
            }.width(184.dp).testTag("armed-bar").background(colors.inverseSurface, CircleShape)
                .padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.resize_range, moving.startPeriod, moving.endPeriod, moving.periodSpan),
                    color = colors.inverseOnSurface, style = MaterialTheme.typography.labelLarge)
                Text(stringResource(R.string.course_move_or_resize),
                    color = colors.inverseOnSurface, style = MaterialTheme.typography.labelSmall)
            }
            return
        }
        Text(when {
            direction != 0 -> stringResource(if (direction < 0) R.string.move_prev else R.string.move_next, week + direction)
            destination != null && destination.first != info.originWeek -> stringResource(R.string.move_destination, destination.first, target)
            else -> target
        }, Modifier.offset {
            val w = 184.dp.toPx()
            val y = if (rect.top > 52.dp.toPx()) rect.top - 52.dp.toPx() else rect.bottom + 12.dp.toPx()
            IntOffset((rect.center.x - w / 2).coerceIn(0f, maxOf(0f, visible.width - w)).roundToInt(),
                y.coerceIn(0f, maxOf(0f, visible.height - 40.dp.toPx())).roundToInt())
        }.width(184.dp).background(colors.inverseSurface, CircleShape).padding(8.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            color = colors.inverseOnSurface, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun MoveScopeDialog(course: Course, week: Int, onDismiss: () -> Unit, onConfirm: (CourseEditScope) -> Unit) {
    var scope by remember(course, week) { mutableStateOf(CourseEditScope.CURRENT_WEEK) }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.course_move_title, course.courseName), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(R.string.course_move_target, TimeUtils.getDayName(course.dayOfWeek), course.startPeriod, course.endPeriod),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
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
                        Text(label, Modifier.weight(1f).padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(scope) }) { Text(stringResource(R.string.edit_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_button_cancel)) } })
}

// 只在 Initial 观察，避免卡片 clickable 消费按下事件后误取消长按。
private suspend fun AwaitPointerEventScope.awaitLongPressInInitial(
    down: PointerInputChange
): PointerInputChange? {
    var latest = down
    val slop = viewConfiguration.touchSlop
    try {
        withTimeout(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeout null
                if (!change.pressed) return@withTimeout null
                if ((change.position - down.position).getDistance() > slop) return@withTimeout null
                if (event.changes.count { it.pressed } > 1) return@withTimeout null
                latest = change
            }
        }
    } catch (_: PointerEventTimeoutCancellationException) {
        return latest
    }
    return null
}
