package com.jaysay.coursetable.widget

import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.annotation.LayoutRes
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.reminder.ReminderScheduler
import com.jaysay.coursetable.data.preferences.ThemeAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.LocalTime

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
    private val variant = WidgetVariant.fromTag(intent.getStringExtra(CourseWidgetProvider.EXTRA_VARIANT))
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
            context, row, widthMode, variant.itemLayoutForAccent(accent), accent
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
 * 条目布局由调用方按材质变体给出（实心 / 毛玻璃），渲染内容完全一致。
 */
internal object WidgetCourseItemViews {
    fun create(
        context: Context,
        row: WidgetCourseRow,
        widthMode: WidgetWidthMode,
        @LayoutRes itemLayoutRes: Int,
        accent: ThemeAccent
    ): RemoteViews =
        RemoteViews(context.packageName, itemLayoutRes).apply {
            WidgetAccent.applyItem(this, accent)
            setTextViewText(R.id.widget_item_time, row.timeLabel)
            setTextViewText(R.id.widget_item_course_name, row.courseName)
            setTextViewText(R.id.widget_item_classroom, "教室 · ${row.classroom}")
            setTextViewText(R.id.widget_item_teacher, "教师 · ${row.teacher}")
            setContentDescription(
                R.id.widget_item_root,
                "${row.timeLabel}，${row.courseName}，教室 ${row.classroom}，教师 ${row.teacher}"
            )
            val courseTextSize = when (widthMode) {
                WidgetWidthMode.COMPACT -> 14f
                WidgetWidthMode.MEDIUM -> 12f
                WidgetWidthMode.EXPANDED -> 13f
            }
            val detailTextSize = if (widthMode == WidgetWidthMode.MEDIUM) 11f else 12f
            setTextViewTextSize(R.id.widget_item_course_name, TypedValue.COMPLEX_UNIT_SP, courseTextSize)
            setTextViewTextSize(R.id.widget_item_classroom, TypedValue.COMPLEX_UNIT_SP, detailTextSize)
            setTextViewTextSize(R.id.widget_item_teacher, TypedValue.COMPLEX_UNIT_SP, detailTextSize)
            setOnClickFillInIntent(
                R.id.widget_item_root,
                Intent().apply {
                    putExtra(ReminderScheduler.EXTRA_TABLE_INDEX, row.tableIndex)
                    putExtra(ReminderScheduler.EXTRA_SERIES_KEY, row.seriesKey)
                }
            )
        }
}
