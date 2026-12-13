package com.jaysay.coursetable.widget

import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.annotation.LayoutRes
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.preferences.ThemeAccent
import com.jaysay.coursetable.data.reminder.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

/**
 * 为小组件的今日/明日课程列表提供可滚动条目（Android 11 及以下的集合路径）。
 * 材质变体由 Provider 通过 [CourseWidgetProvider.EXTRA_VARIANT] 明确传入，服务不读全局状态。
 */
class CourseWidgetRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        CourseWidgetRemoteViewsFactory(applicationContext, intent)
}

internal class CourseWidgetRemoteViewsFactory(
    private val context: Context,
    intent: Intent
) : RemoteViewsService.RemoteViewsFactory {
    private val dayOffset = intent.getIntExtra(CourseWidgetProvider.EXTRA_DAY_OFFSET, 0).coerceIn(0, 1)
    private val widthMode = runCatching {
        WidgetWidthMode.valueOf(intent.getStringExtra(CourseWidgetProvider.EXTRA_WIDTH_MODE).orEmpty())
    }.getOrDefault(WidgetWidthMode.COMPACT)
    private val heightMode = runCatching {
        WidgetHeightMode.valueOf(intent.getStringExtra(CourseWidgetProvider.EXTRA_HEIGHT_MODE).orEmpty())
    }.getOrDefault(WidgetHeightMode.EXPANDED)
    private val variant = WidgetVariant.fromTag(intent.getStringExtra(CourseWidgetProvider.EXTRA_VARIANT))
    private val dayPrefix: String? =
        if (heightMode == WidgetHeightMode.COMPACT && widthMode != WidgetWidthMode.COMPACT) {
            if (dayOffset == 0) "今日" else "明日"
        } else {
            null
        }

    /** 每次刷新都从偏好重读，服务重用时也不会沿用旧强调色。 */
    private var accent = ThemeAccent.TEAL
    private var date: LocalDate = LocalDate.now().plusDays(dayOffset.toLong())
    private var rows: List<WidgetCourseRow> = emptyList()

    override fun onCreate() = Unit

    override fun onDataSetChanged() {
        date = LocalDate.now().plusDays(dayOffset.toLong())
        rows = runBlocking(Dispatchers.IO) {
            accent = WidgetAccent.accentOf(context)
            WidgetScheduleLoader.loadActive(context)?.let { active ->
                val afterMinute = if (dayOffset == 0) {
                    LocalTime.now().let { it.hour * 60 + it.minute }
                } else null
                WidgetScheduleBuilder.build(
                    active.table,
                    active.tableIndex,
                    date,
                    afterMinute = afterMinute
                ).courses
            }.orEmpty()
        }
    }

    override fun onDestroy() {
        rows = emptyList()
    }

    override fun getCount(): Int = rows.size

    override fun getViewAt(position: Int): RemoteViews? {
        val row = rows.getOrNull(position) ?: return null
        return WidgetCourseItemViews.create(
            context = context,
            row = row,
            widthMode = widthMode,
            itemLayoutRes = variant.itemLayoutForAccent(accent),
            accent = accent,
            heightMode = heightMode,
            dayPrefix = dayPrefix
        )
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = ThemeAccent.entries.size

    override fun getItemId(position: Int): Long =
        rows.getOrNull(position)?.stableId(date) ?: position.toLong()

    override fun hasStableIds(): Boolean = true
}

/**
 * 新旧小组件集合实现共用同一份条目渲染，避免不同 Android 版本显示分叉；
 * 条目布局由调用方按材质变体给出（实心 / 毛玻璃），渲染内容按宽高档位自适应。
 */
internal object WidgetCourseItemViews {
    fun create(
        context: Context,
        row: WidgetCourseRow,
        widthMode: WidgetWidthMode,
        @LayoutRes itemLayoutRes: Int,
        accent: ThemeAccent,
        heightMode: WidgetHeightMode = WidgetHeightMode.EXPANDED,
        dayPrefix: String? = null
    ): RemoteViews =
        RemoteViews(context.packageName, itemLayoutRes).apply {
            WidgetAccent.applyItem(this, accent)
            val spec = WidgetLayoutSpecs.itemSpecFor(widthMode, heightMode)
            setViewPadding(
                R.id.widget_item_root,
                dpToPx(context, spec.itemPadding.start),
                dpToPx(context, spec.itemPadding.top),
                dpToPx(context, spec.itemPadding.end),
                dpToPx(context, spec.itemPadding.bottom)
            )
            val timeText = if (heightMode == WidgetHeightMode.COMPACT) {
                val compactBase = "${row.timeLabel} · ${row.classroom}"
                if (dayPrefix.isNullOrBlank()) compactBase else "$dayPrefix $compactBase"
            } else {
                row.timeLabel
            }
            setTextViewText(R.id.widget_item_time, timeText)
            setTextViewTextSize(R.id.widget_item_time, TypedValue.COMPLEX_UNIT_SP, spec.timeTextSizeSp)

            setTextViewText(R.id.widget_item_course_name, row.courseName)
            setTextViewTextSize(R.id.widget_item_course_name, TypedValue.COMPLEX_UNIT_SP, spec.courseNameTextSizeSp)
            setInt(R.id.widget_item_course_name, "setMaxLines", spec.courseNameMaxLines)

            setViewVisibility(R.id.widget_item_classroom, if (spec.showClassroom) View.VISIBLE else View.GONE)
            if (spec.showClassroom) {
                val classroomText = if (spec.mergeTeacherIntoClassroom) {
                    "${row.classroom} · ${row.teacher}"
                } else {
                    "教室 · ${row.classroom}"
                }
                setTextViewText(R.id.widget_item_classroom, classroomText)
                setTextViewTextSize(R.id.widget_item_classroom, TypedValue.COMPLEX_UNIT_SP, spec.detailTextSizeSp)
                setInt(R.id.widget_item_classroom, "setMaxLines", spec.classroomMaxLines)
            }

            setViewVisibility(R.id.widget_item_teacher, if (spec.showTeacher) View.VISIBLE else View.GONE)
            if (spec.showTeacher) {
                setTextViewText(R.id.widget_item_teacher, "教师 · ${row.teacher}")
                setTextViewTextSize(R.id.widget_item_teacher, TypedValue.COMPLEX_UNIT_SP, spec.detailTextSizeSp)
                setInt(R.id.widget_item_teacher, "setMaxLines", spec.teacherMaxLines)
            }

            setContentDescription(
                R.id.widget_item_root,
                "${row.timeLabel}，${row.courseName}，教室 ${row.classroom}，教师 ${row.teacher}"
            )
            setOnClickFillInIntent(
                R.id.widget_item_root,
                Intent().apply {
                    putExtra(ReminderScheduler.EXTRA_TABLE_INDEX, row.tableIndex)
                    putExtra(ReminderScheduler.EXTRA_SERIES_KEY, row.seriesKey)
                }
            )
        }

    private fun dpToPx(context: Context, dp: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            context.resources.displayMetrics
        ).roundToInt()
}
