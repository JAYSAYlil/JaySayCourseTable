package com.jaysay.coursetable.ui.screen
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.ui.components.AppHairlineDivider
import com.jaysay.coursetable.ui.components.AppIconButton as IconButton
import com.jaysay.coursetable.ui.components.AppPanel
import com.jaysay.coursetable.ui.components.AppSectionHeader
import com.jaysay.coursetable.ui.components.AppTopBar
import com.jaysay.coursetable.ui.components.HeroRegistry
import com.jaysay.coursetable.ui.theme.*
import com.jaysay.coursetable.util.TimeUtils
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun CourseDetailScreen(
    course: Course,
    allCourses: List<Course> = listOf(course),
    onClose: () -> Unit,
    onEdit: ((Course) -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    occurrenceWeek: Int? = null
) {
    BackHandler(onBack = onClose)
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    // 与课表网格共用同一“最终色”映射算法，保证同一课程在两处的颜色一致。
    val courseColorMap = remember(allCourses, dark) { buildResolvedCourseColorMap(allCourses, dark) }
    val courseColor = courseColorMap[course.uniqueKey]
        ?: courseColorMap[course.courseName]
        ?: coursePalette(dark).first()
    val headerTextColors = remember(courseColor, dark) { courseCardTextColors(courseColor, dark) }
    val headerBorderColor = remember(courseColor, dark) { courseCardBorderColor(courseColor, dark) }
    val density = LocalDensity.current
    val currentOnClose by rememberUpdatedState(onClose)
    val headerCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(headerCoords) {
        onDispose { headerCoords[0]?.let(HeroRegistry::unregisterHeader) }
    }
    // 阈值用 dp 表达（跨密度一致），数值对齐 v3.4.27 的手感：240px / 800px·s⁻¹ 在 2.75x 密度下
    // 约等于 88dp / 300dp·s⁻¹。之前写成 120dp / 800dp·s⁻¹，等于行程 1.4 倍、甩动门槛 3 倍，明显更难关闭。
    val dismissDistance = with(density) { 88.dp.toPx() }
    val dismissVelocity = with(density) { 300.dp.toPx() }
    // 使用 State 对象引用而非顶层解包，下拉与回弹动画期间 0 次整页重组。
    val dismissRawState = remember { mutableFloatStateOf(0f) }
    val dismissDraggingState = remember { mutableStateOf(false) }
    val returnOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var returnJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val velocityTracker = remember { androidx.compose.ui.input.pointer.util.VelocityTracker() }
    fun returnToRest(velocity: Float = 0f) {
        returnJob?.cancel()
        returnJob = scope.launch {
            returnOffset.snapTo(dismissRawState.floatValue)
            dismissDraggingState.value = false
            returnOffset.animateTo(0f, Motion.momentum(), initialVelocity = velocity)
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.detail_title),
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.detail_back)) }
                },
                actions = {
                    if (onEdit != null) {
                        IconButton(onClick = { onEdit(course) }) { Icon(Icons.Rounded.Edit, stringResource(R.string.detail_edit)) }
                    }
                    if (onDelete != null) {
                        IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, stringResource(R.string.detail_delete), tint = MaterialTheme.colorScheme.error) }
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .offset {
                    val currentOffset = if (dismissDraggingState.value) dismissRawState.floatValue else returnOffset.value
                    androidx.compose.ui.unit.IntOffset(0, currentOffset.roundToInt())
                }
                .graphicsLayer {
                    val currentOffset = if (dismissDraggingState.value) dismissRawState.floatValue else returnOffset.value
                    val progress = (currentOffset / (dismissDistance * 2.5f)).coerceIn(0f, 1f)
                    scaleX = 1f - 0.04f * progress
                    scaleY = scaleX
                }
                .verticalScroll(rememberScrollState())
        ) {
            // Track the finger directly; animate only the return after release.
            // Hero 转场详情端：头部完成测量后回写 bounds，正向飞行的终点由此获得。
            Surface(
                modifier = Modifier
                    .onGloballyPositioned { coords ->
                        headerCoords[0] = coords
                        if (!dismissDraggingState.value && returnOffset.value == 0f) {
                            HeroRegistry.registerHeader(coords)
                        }
                    }
                    // 只以阈值为 key：父级每次重组都会新建 onClose，把它当 key 会在拖动中途重建
                    // 手势处理器（且不会回调 onDragCancel），导致内容跳回或卡在拖到一半的位置。
                    .pointerInput(dismissDistance, dismissVelocity) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                returnJob?.cancel()
                                dismissRawState.floatValue = returnOffset.value
                                dismissDraggingState.value = true
                                velocityTracker.resetTracking()
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                // The content itself moves: track in the stationary parent space.
                                velocityTracker.addPosition(change.uptimeMillis,
                                    change.position + androidx.compose.ui.geometry.Offset(0f, dismissRawState.floatValue))
                                dismissRawState.floatValue = (dismissRawState.floatValue + dragAmount).coerceAtLeast(0f)
                            },
                            onDragEnd = {
                                val velocity = velocityTracker.calculateVelocity().y
                                velocityTracker.resetTracking()
                                if (dismissRawState.floatValue > dismissDistance || (dismissRawState.floatValue > 0f && velocity > dismissVelocity)) {
                                    currentOnClose()
                                } else returnToRest(velocity)
                            },
                            onDragCancel = {
                                velocityTracker.resetTracking()
                                returnToRest()
                            }
                        )
                    }
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.screenH, vertical = AppSpacing.lg),
                shape = AppShapes.card,
                color = courseColor.copy(alpha = if (dark) 0.22f else 0.15f),
                border = BorderStroke(0.5.dp, headerBorderColor)
            ) {
                Column(modifier = Modifier.padding(AppSpacing.cardInner)) {
                    // Course name
                    Text(
                        text = course.courseName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = headerTextColors.first
                    )
                    Spacer(Modifier.height(AppSpacing.sm))
                    val summary = listOfNotNull(
                        occurrenceWeek?.let { stringResource(R.string.course_week_number, it) },
                        stringResource(
                            R.string.detail_schedule_chip, TimeUtils.getDayName(course.dayOfWeek),
                            course.startPeriod, course.endPeriod
                        ),
                        if (course.credits > 0f) stringResource(R.string.detail_credits_chip, course.credits) else null,
                        course.courseType.takeIf { it.isNotBlank() }
                    )
                    Text(
                        summary.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = headerTextColors.second
                    )
                }
            }

            // Detail sections
            Column(
                modifier = Modifier.padding(horizontal = AppSpacing.screenH)
            ) {
                val basic = listOf(
                    stringResource(R.string.detail_course_id) to course.courseId,
                    stringResource(R.string.detail_class_number) to course.classNumber,
                    stringResource(R.string.detail_department) to course.department,
                    stringResource(R.string.detail_course_category) to course.courseCategory,
                    stringResource(R.string.detail_assessment_method) to course.assessmentMethod
                ).filter { it.second.isNotBlank() }
                if (basic.isNotEmpty()) {
                    AppSectionHeader(stringResource(R.string.detail_section_basic))
                    DetailCard(basic)
                    Spacer(Modifier.height(AppSpacing.lg))
                }

                AppSectionHeader(stringResource(R.string.detail_section_class))
                val classInfo = listOf(
                    stringResource(R.string.detail_teacher) to course.teacher,
                    stringResource(R.string.detail_classroom) to course.classroom,
                    stringResource(R.string.detail_class_time) to stringResource(
                        R.string.detail_class_time_value, TimeUtils.getDayName(course.dayOfWeek),
                        TimeUtils.formatPeriodRange(course.startPeriod, course.endPeriod)
                    ),
                    stringResource(R.string.detail_weeks) to TimeUtils.formatWeeks(course.weeks),
                    stringResource(R.string.detail_teaching_method) to
                        if (course.isOnline) stringResource(R.string.detail_online_teaching) else ""
                ).filter { it.second.isNotBlank() }
                DetailCard(classInfo)

                if (course.notes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(AppSpacing.lg))
                    AppSectionHeader(stringResource(R.string.detail_notes))
                    AppPanel {
                        Text(
                            text = course.notes,
                            modifier = Modifier.padding(AppSpacing.cardInner),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun DetailCard(rows: List<Pair<String, String>>) {
    AppPanel {
        Column(Modifier.padding(horizontal = AppSpacing.cardInner, vertical = 4.dp)) {
            rows.forEachIndexed { index, (label, value) ->
                if (index > 0) AppHairlineDivider()
                DetailRow(label, value)
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(84.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
