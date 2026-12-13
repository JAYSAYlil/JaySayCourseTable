package com.jaysay.coursetable.widget

import kotlin.math.hypot

/**
 * 桌面小组件高度档位：按实际可用高度自动切换“单行横幅 / 紧凑双行 / 舒展多行”。
 *
 * 与 [WidgetWidthMode] 正交组合为 3×3 响应矩阵，兼容不同厂商桌面（如 4×7、5×7、4×6、5×6 等）
 * 在默认放置、横竖屏切换、网格迁移和手动拉伸下的所有高度。
 */
internal enum class WidgetHeightMode(val referenceHeightDp: Int) {
    /** 单行横幅模式（如 4×7 / 5×7 / 5×6 的 N×1 单行卡片，或横屏矮卡片）：< 115dp */
    COMPACT(76),

    /** 紧凑双行模式（如 4×7 / 5×7 的 N×2 双行卡片，高度通常 125..170dp）：115..174dp */
    MEDIUM(148),

    /** 舒展标准模式（如 5×6 宽松双行，或任何桌面的 N×3 / N×4 / N×5 多行卡片）：>= 175dp */
    EXPANDED(210);

    companion object {
        fun fromHeight(heightDp: Int): WidgetHeightMode = when {
            heightDp < 115 -> COMPACT
            heightDp < 175 -> MEDIUM
            else -> EXPANDED
        }
    }
}

internal data class WidgetPaddingDp(
    val start: Int,
    val top: Int,
    val end: Int,
    val bottom: Int
)

internal data class WidgetCourseItemSpec(
    val itemPadding: WidgetPaddingDp,
    val timeTextSizeSp: Float,
    val courseNameTextSizeSp: Float,
    val courseNameMaxLines: Int,
    val detailTextSizeSp: Float,
    val showClassroom: Boolean,
    val classroomMaxLines: Int,
    val showTeacher: Boolean,
    val teacherMaxLines: Int,
    val mergeTeacherIntoClassroom: Boolean
)

internal data class WidgetLayoutSpec(
    val widthMode: WidgetWidthMode,
    val heightMode: WidgetHeightMode,
    val rootPadding: WidgetPaddingDp,
    val headerBottomPaddingDp: Int,
    val dateTextSizeSp: Float,
    val weekdayTextSizeSp: Float,
    val weekdayPadding: WidgetPaddingDp,
    val useShortWeekdayLabel: Boolean,
    val showHeaderDivider: Boolean,
    val columnsTopPaddingDp: Int,
    val showColumnTitles: Boolean,
    val columnTitleBottomPaddingDp: Int,
    val showTomorrowColumn: Boolean,
    val emptyTextSizeSp: Float,
    val itemSpec: WidgetCourseItemSpec
)

/**
 * 跨厂商小组件尺寸解析与 Android 12+ 笛卡尔积断点网格。
 *
 * 1. AOSP / Pixel / OneUI 在竖屏时通常将真实高度放在 `OPTION_APPWIDGET_MAX_HEIGHT`，
 *    而把横屏高度放在 `OPTION_APPWIDGET_MIN_HEIGHT`。
 * 2. 部分锁定竖屏的国产桌面只在 `MIN_WIDTH` / `MIN_HEIGHT` 写入当前尺寸，`MAX_*` 为 0。
 * 3. 部分桌面首次添加时传全 0 空 Bundle。
 */
internal object WidgetSizeResolver {
    val WIDTH_BREAKPOINTS: List<Pair<WidgetWidthMode, Float>> = listOf(
        WidgetWidthMode.COMPACT to 1f,
        WidgetWidthMode.MEDIUM to 220f,
        WidgetWidthMode.EXPANDED to 270f
    )

    val HEIGHT_BREAKPOINTS: List<Pair<WidgetHeightMode, Float>> = listOf(
        WidgetHeightMode.COMPACT to 1f,
        WidgetHeightMode.MEDIUM to 115f,
        WidgetHeightMode.EXPANDED to 175f
    )

    /** 构建 3×3 完整笛卡尔积 `(widthMode, heightMode) -> (breakpointWidthDp, breakpointHeightDp)`。 */
    fun cartesianBreakpoints(): List<Triple<WidgetWidthMode, WidgetHeightMode, Pair<Float, Float>>> =
        buildList {
            for ((widthMode, widthDp) in WIDTH_BREAKPOINTS) {
                for ((heightMode, heightDp) in HEIGHT_BREAKPOINTS) {
                    add(Triple(widthMode, heightMode, widthDp to heightDp))
                }
            }
        }

    fun resolveDimensionsDp(
        minWidthDp: Int,
        maxWidthDp: Int,
        minHeightDp: Int,
        maxHeightDp: Int,
        isLandscape: Boolean
    ): Pair<Int, Int> {
        val widthDp = if (isLandscape) {
            maxWidthDp.takeIf { it > 0 }
                ?: minWidthDp.takeIf { it > 0 }
                ?: WidgetWidthMode.EXPANDED.referenceWidthDp
        } else {
            minWidthDp.takeIf { it > 0 }
                ?: maxWidthDp.takeIf { it > 0 }
                ?: WidgetWidthMode.COMPACT.referenceWidthDp
        }
        val heightDp = if (isLandscape) {
            minHeightDp.takeIf { it > 0 }
                ?: maxHeightDp.takeIf { it > 0 }
                ?: WidgetHeightMode.COMPACT.referenceHeightDp
        } else {
            maxHeightDp.takeIf { it > 0 }
                ?: minHeightDp.takeIf { it > 0 }
                ?: WidgetHeightMode.EXPANDED.referenceHeightDp
        }
        return widthDp to heightDp
    }

    fun resolveModes(
        minWidthDp: Int,
        maxWidthDp: Int,
        minHeightDp: Int,
        maxHeightDp: Int,
        isLandscape: Boolean
    ): Pair<WidgetWidthMode, WidgetHeightMode> {
        val (widthDp, heightDp) = resolveDimensionsDp(
            minWidthDp = minWidthDp,
            maxWidthDp = maxWidthDp,
            minHeightDp = minHeightDp,
            maxHeightDp = maxHeightDp,
            isLandscape = isLandscape
        )
        return WidgetWidthMode.fromMinWidth(widthDp) to WidgetHeightMode.fromHeight(heightDp)
    }

    /** 模拟 AOSP `RemoteViews.findRemoteViewsToApply` 的断点匹配算法，供单测校验。 */
    fun matchCartesianBreakpoint(
        actualWidthDp: Float,
        actualHeightDp: Float
    ): Pair<WidgetWidthMode, WidgetHeightMode> {
        val grid = cartesianBreakpoints()
        val epsilon = 0.5f
        val eligible = grid.filter { (_, _, size) ->
            size.first <= actualWidthDp + epsilon && size.second <= actualHeightDp + epsilon
        }
        val picked = if (eligible.isNotEmpty()) {
            eligible.minBy { (_, _, size) ->
                hypot((actualWidthDp - size.first).toDouble(), (actualHeightDp - size.second).toDouble())
            }
        } else {
            grid.minBy { (_, _, size) -> size.first * size.second }
        }
        return picked.first to picked.second
    }
}

internal object WidgetLayoutSpecs {
    fun specFor(widthMode: WidgetWidthMode, heightMode: WidgetHeightMode): WidgetLayoutSpec {
        val showTomorrow = widthMode != WidgetWidthMode.COMPACT
        val useShortWeekday = widthMode == WidgetWidthMode.COMPACT
        return when (heightMode) {
            WidgetHeightMode.COMPACT -> WidgetLayoutSpec(
                widthMode = widthMode,
                heightMode = heightMode,
                rootPadding = if (widthMode == WidgetWidthMode.COMPACT) {
                    WidgetPaddingDp(9, 6, 9, 6)
                } else {
                    WidgetPaddingDp(10, 6, 10, 6)
                },
                headerBottomPaddingDp = 0,
                dateTextSizeSp = if (widthMode == WidgetWidthMode.COMPACT) 12.5f else 13.5f,
                weekdayTextSizeSp = 10f,
                weekdayPadding = WidgetPaddingDp(6, 2, 6, 2),
                useShortWeekdayLabel = useShortWeekday,
                showHeaderDivider = false,
                columnsTopPaddingDp = 3,
                showColumnTitles = false,
                columnTitleBottomPaddingDp = 0,
                showTomorrowColumn = showTomorrow,
                emptyTextSizeSp = 11.5f,
                itemSpec = itemSpecFor(widthMode, heightMode)
            )

            WidgetHeightMode.MEDIUM -> WidgetLayoutSpec(
                widthMode = widthMode,
                heightMode = heightMode,
                rootPadding = if (widthMode == WidgetWidthMode.EXPANDED) {
                    WidgetPaddingDp(11, 8, 11, 8)
                } else {
                    WidgetPaddingDp(10, 8, 10, 8)
                },
                headerBottomPaddingDp = 5,
                dateTextSizeSp = when (widthMode) {
                    WidgetWidthMode.COMPACT -> 14f
                    WidgetWidthMode.MEDIUM -> 15f
                    WidgetWidthMode.EXPANDED -> 15.5f
                },
                weekdayTextSizeSp = 10.5f,
                weekdayPadding = WidgetPaddingDp(7, 2, 7, 2),
                useShortWeekdayLabel = useShortWeekday,
                showHeaderDivider = true,
                columnsTopPaddingDp = 4,
                showColumnTitles = true,
                columnTitleBottomPaddingDp = 3,
                showTomorrowColumn = showTomorrow,
                emptyTextSizeSp = 12f,
                itemSpec = itemSpecFor(widthMode, heightMode)
            )

            WidgetHeightMode.EXPANDED -> WidgetLayoutSpec(
                widthMode = widthMode,
                heightMode = heightMode,
                rootPadding = if (widthMode == WidgetWidthMode.COMPACT) {
                    WidgetPaddingDp(10, 10, 10, 10)
                } else {
                    WidgetPaddingDp(12, 10, 12, 10)
                },
                headerBottomPaddingDp = 7,
                dateTextSizeSp = if (widthMode == WidgetWidthMode.COMPACT) 15f else 17f,
                weekdayTextSizeSp = 11f,
                weekdayPadding = WidgetPaddingDp(8, 3, 8, 3),
                useShortWeekdayLabel = useShortWeekday,
                showHeaderDivider = true,
                columnsTopPaddingDp = 6,
                showColumnTitles = true,
                columnTitleBottomPaddingDp = 4,
                showTomorrowColumn = showTomorrow,
                emptyTextSizeSp = 12f,
                itemSpec = itemSpecFor(widthMode, heightMode)
            )
        }
    }

    fun itemSpecFor(widthMode: WidgetWidthMode, heightMode: WidgetHeightMode): WidgetCourseItemSpec =
        when (heightMode) {
            WidgetHeightMode.COMPACT -> WidgetCourseItemSpec(
                itemPadding = WidgetPaddingDp(7, 3, 7, 3),
                timeTextSizeSp = 10f,
                courseNameTextSizeSp = 11.5f,
                courseNameMaxLines = 1,
                detailTextSizeSp = 10f,
                showClassroom = false,
                classroomMaxLines = 1,
                showTeacher = false,
                teacherMaxLines = 1,
                mergeTeacherIntoClassroom = false
            )

            WidgetHeightMode.MEDIUM -> WidgetCourseItemSpec(
                itemPadding = WidgetPaddingDp(8, 5, 8, 5),
                timeTextSizeSp = 10.5f,
                courseNameTextSizeSp = when (widthMode) {
                    WidgetWidthMode.COMPACT -> 13f
                    WidgetWidthMode.MEDIUM -> 12f
                    WidgetWidthMode.EXPANDED -> 12.5f
                },
                courseNameMaxLines = 2,
                detailTextSizeSp = 11f,
                showClassroom = true,
                classroomMaxLines = 2,
                showTeacher = false,
                teacherMaxLines = 1,
                mergeTeacherIntoClassroom = true
            )

            WidgetHeightMode.EXPANDED -> WidgetCourseItemSpec(
                itemPadding = WidgetPaddingDp(8, 7, 8, 7),
                timeTextSizeSp = 11f,
                courseNameTextSizeSp = when (widthMode) {
                    WidgetWidthMode.COMPACT -> 14f
                    WidgetWidthMode.MEDIUM -> 12f
                    WidgetWidthMode.EXPANDED -> 13f
                },
                courseNameMaxLines = Int.MAX_VALUE,
                detailTextSizeSp = if (widthMode == WidgetWidthMode.MEDIUM) 11f else 12f,
                showClassroom = true,
                classroomMaxLines = Int.MAX_VALUE,
                showTeacher = true,
                teacherMaxLines = Int.MAX_VALUE,
                mergeTeacherIntoClassroom = false
            )
        }
}
