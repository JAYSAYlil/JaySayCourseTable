package com.jaysay.coursetable.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import com.jaysay.coursetable.MainActivity
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.diagnostics.ServiceStatusStore
import com.jaysay.coursetable.data.model.TodayAgenda
import com.jaysay.coursetable.data.model.TodayAgendaCalculator
import com.jaysay.coursetable.data.model.TodayAgendaPhase
import com.jaysay.coursetable.data.preferences.ThemeAccent
import com.jaysay.coursetable.util.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Calendar
import kotlin.math.roundToInt

/** 桌面小组件：支持双向自由拉伸，按宽高档位自适应单行横幅、紧凑双行与多行展开布局。 */
open class CourseWidgetProvider : AppWidgetProvider() {

    /**
     * 材质变体：子类只覆盖它就能整套换成毛玻璃布局，
     * 数据、渲染、刷新与尺寸自适应逻辑全部共用，不做第二份实现。
     */
    internal open val variant: WidgetVariant get() = WidgetVariant.SOLID

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 同上：小组件刷新路径不允许未预期异常崩溃进程。
                runCatching { updateWidgets(context, appWidgetManager, appWidgetIds) }
                    .onFailure { ServiceStatusStore.record(context, "widget", false) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action in REFRESH_ACTIONS) {
            val manager = AppWidgetManager.getInstance(context)
            // 用运行时的实际子类取 id：毛玻璃变体收到的系统广播只刷新自己那批小组件。
            val ids = manager.getAppWidgetIds(ComponentName(context, javaClass))
            onUpdate(context, manager, ids)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val optionsSnapshot = Bundle(newOptions)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                runCatching {
                    updateWidgets(
                        context = context,
                        appWidgetManager = appWidgetManager,
                        appWidgetIds = intArrayOf(appWidgetId),
                        overrideOptions = mapOf(appWidgetId to optionsSnapshot)
                    )
                }.onFailure { ServiceStatusStore.record(context, "widget", false) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelScheduledRefresh(context, javaClass)
    }

    private suspend fun updateWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        overrideOptions: Map<Int, Bundle> = emptyMap()
    ) {
        if (appWidgetIds.isEmpty()) return
        val active = WidgetScheduleLoader.loadActive(context)
        // 小组件按强调色选主题包装布局；文字色由宿主配置解析 values/values-night。
        val accent = WidgetAccent.accentOf(context)
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        val nowMinute = Calendar.getInstance().let {
            it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE)
        }
        val todaySchedule = active?.let {
            WidgetScheduleBuilder.build(it.table, it.tableIndex, today, afterMinute = nowMinute)
        }
        val tomorrowSchedule = active?.let { WidgetScheduleBuilder.build(it.table, it.tableIndex, tomorrow) }
        val agenda = active?.let { item ->
            TodayAgendaCalculator.calculate(
                courses = item.table.courses,
                periods = item.table.periods,
                semesterStart = item.table.semesterStart,
                totalWeeks = item.table.totalWeeks,
                date = today,
                minuteOfDay = nowMinute,
                excludedWeeks = item.table.excludedWeeks.toSet(),
                exceptions = item.table.dateExceptions
            )
        }

        val isLandscape =
            context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        appWidgetIds.forEach { widgetId ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val responsiveViews = buildModernResponsiveRemoteViews(
                    context = context,
                    widgetId = widgetId,
                    active = active,
                    today = today,
                    tomorrow = tomorrow,
                    todaySchedule = todaySchedule,
                    tomorrowSchedule = tomorrowSchedule,
                    accent = accent
                )
                appWidgetManager.updateAppWidget(widgetId, responsiveViews)
            } else {
                val storedOptions = appWidgetManager.getAppWidgetOptions(widgetId)
                val mergedOptions = Bundle(storedOptions).apply {
                    overrideOptions[widgetId]?.let { putAll(it) }
                }
                val (widthMode, heightMode) = WidgetSizeResolver.resolveModes(
                    minWidthDp = mergedOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0),
                    maxWidthDp = mergedOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0),
                    minHeightDp = mergedOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0),
                    maxHeightDp = mergedOptions.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0),
                    isLandscape = isLandscape
                )
                val views = buildSizedRemoteViews(
                    context = context,
                    widgetId = widgetId,
                    widthMode = widthMode,
                    heightMode = heightMode,
                    active = active,
                    today = today,
                    tomorrow = tomorrow,
                    todaySchedule = todaySchedule,
                    tomorrowSchedule = tomorrowSchedule,
                    accent = accent
                )
                appWidgetManager.updateAppWidget(widgetId, views)
                notifyLegacyCollectionChanged(appWidgetManager, widgetId, R.id.widget_today_list)
                if (widthMode != WidgetWidthMode.COMPACT) {
                    notifyLegacyCollectionChanged(appWidgetManager, widgetId, R.id.widget_tomorrow_list)
                }
            }
        }
        scheduleNextRefresh(context, agenda, javaClass)
        ServiceStatusStore.record(context, "widget", true)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun buildModernResponsiveRemoteViews(
        context: Context,
        widgetId: Int,
        active: WidgetActiveTable?,
        today: LocalDate,
        tomorrow: LocalDate,
        todaySchedule: WidgetDaySchedule?,
        tomorrowSchedule: WidgetDaySchedule?,
        accent: ThemeAccent
    ): RemoteViews {
        val sizeMap = linkedMapOf<SizeF, RemoteViews>()
        for ((widthMode, heightMode, sizePair) in WidgetSizeResolver.cartesianBreakpoints()) {
            sizeMap[SizeF(sizePair.first, sizePair.second)] = buildSizedRemoteViews(
                context = context,
                widgetId = widgetId,
                widthMode = widthMode,
                heightMode = heightMode,
                active = active,
                today = today,
                tomorrow = tomorrow,
                todaySchedule = todaySchedule,
                tomorrowSchedule = tomorrowSchedule,
                accent = accent
            )
        }
        return RemoteViews(sizeMap)
    }

    private fun buildSizedRemoteViews(
        context: Context,
        widgetId: Int,
        widthMode: WidgetWidthMode,
        heightMode: WidgetHeightMode,
        active: WidgetActiveTable?,
        today: LocalDate,
        tomorrow: LocalDate,
        todaySchedule: WidgetDaySchedule?,
        tomorrowSchedule: WidgetDaySchedule?,
        accent: ThemeAccent
    ): RemoteViews {
        val spec = WidgetLayoutSpecs.specFor(widthMode, heightMode)
        val views = RemoteViews(context.packageName, variant.layoutForAccent(accent))
        WidgetAccent.applyHeader(views, accent)

        views.setViewPadding(
            R.id.widget_root,
            dpToPx(context, spec.rootPadding.start),
            dpToPx(context, spec.rootPadding.top),
            dpToPx(context, spec.rootPadding.end),
            dpToPx(context, spec.rootPadding.bottom)
        )
        views.setViewPadding(
            R.id.widget_header,
            0,
            0,
            0,
            dpToPx(context, spec.headerBottomPaddingDp)
        )

        // 课表名与日期同行显示（“8月27日 · 课表名”），无课表或名称为空时只显示日期。
        val dateText = "${today.monthValue}月${today.dayOfMonth}日"
        val tableName = WidgetCalendarPresentation.tableNameLabel(active?.table?.name)
        views.setTextViewText(
            R.id.widget_date,
            if (tableName.isEmpty()) dateText else "$dateText · $tableName"
        )
        views.setTextViewTextSize(R.id.widget_date, TypedValue.COMPLEX_UNIT_SP, spec.dateTextSizeSp)

        val shortDayName = TimeUtils.getDayName(today.dayOfWeek.value).removePrefix("周")
        val weekday = if (spec.useShortWeekdayLabel) "周$shortDayName" else "星期$shortDayName"
        val headerBadge = WidgetCalendarPresentation.headerBadge(weekday, todaySchedule)
        views.setTextViewText(R.id.widget_weekday, headerBadge)
        views.setTextViewTextSize(R.id.widget_weekday, TypedValue.COMPLEX_UNIT_SP, spec.weekdayTextSizeSp)
        views.setViewPadding(
            R.id.widget_weekday,
            dpToPx(context, spec.weekdayPadding.start),
            dpToPx(context, spec.weekdayPadding.top),
            dpToPx(context, spec.weekdayPadding.end),
            dpToPx(context, spec.weekdayPadding.bottom)
        )
        views.setContentDescription(
            R.id.widget_header,
            listOf(dateText, tableName.ifEmpty { null }, headerBadge)
                .filterNotNull()
                .joinToString("，")
        )

        views.setViewVisibility(
            R.id.widget_header_divider,
            if (spec.showHeaderDivider) View.VISIBLE else View.GONE
        )
        views.setViewPadding(
            R.id.widget_columns,
            0,
            dpToPx(context, spec.columnsTopPaddingDp),
            0,
            0
        )

        val titleVisibility = if (spec.showColumnTitles) View.VISIBLE else View.GONE
        views.setViewVisibility(R.id.widget_today_title, titleVisibility)
        views.setViewVisibility(R.id.widget_tomorrow_title, titleVisibility)
        if (spec.showColumnTitles) {
            val titleBottomPx = dpToPx(context, spec.columnTitleBottomPaddingDp)
            views.setViewPadding(R.id.widget_today_title, 0, 0, 0, titleBottomPx)
            views.setViewPadding(R.id.widget_tomorrow_title, 0, 0, 0, titleBottomPx)
            views.setTextViewText(
                R.id.widget_today_title,
                WidgetCalendarPresentation.sectionTitle(
                    "今日课程", today, todaySchedule?.courses?.size ?: 0, widthMode, todaySchedule
                )
            )
            views.setTextViewText(
                R.id.widget_tomorrow_title,
                WidgetCalendarPresentation.sectionTitle(
                    "明日课程", tomorrow, tomorrowSchedule?.courses?.size ?: 0, widthMode, tomorrowSchedule
                )
            )
        }

        val todayEmptyText = if (heightMode == WidgetHeightMode.COMPACT) {
            if (active == null) "暂无课表 · 点击打开"
            else WidgetCalendarPresentation.compactEmptyText("今日", "今日无课", todaySchedule)
        } else {
            if (active == null) "暂无课表数据\n点击打开应用"
            else WidgetCalendarPresentation.emptyText("今日无课", todaySchedule)
        }
        val tomorrowEmptyText = if (heightMode == WidgetHeightMode.COMPACT) {
            WidgetCalendarPresentation.compactEmptyText("明日", "明日无课", tomorrowSchedule)
        } else {
            WidgetCalendarPresentation.emptyText("明日无课", tomorrowSchedule)
        }
        views.setTextViewText(R.id.widget_today_empty, todayEmptyText)
        views.setTextViewTextSize(R.id.widget_today_empty, TypedValue.COMPLEX_UNIT_SP, spec.emptyTextSizeSp)
        views.setTextViewText(R.id.widget_tomorrow_empty, tomorrowEmptyText)
        views.setTextViewTextSize(R.id.widget_tomorrow_empty, TypedValue.COMPLEX_UNIT_SP, spec.emptyTextSizeSp)

        val showTomorrow = spec.showTomorrowColumn
        views.setViewVisibility(R.id.widget_tomorrow_column, if (showTomorrow) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_column_divider, if (showTomorrow) View.VISIBLE else View.GONE)

        val useDayPrefix = heightMode == WidgetHeightMode.COMPACT && showTomorrow
        bindCourseList(
            context = context,
            views = views,
            widgetId = widgetId,
            listId = R.id.widget_today_list,
            emptyId = R.id.widget_today_empty,
            dayOffset = 0,
            widthMode = widthMode,
            heightMode = heightMode,
            dayPrefix = if (useDayPrefix) "今日" else null,
            schedule = todaySchedule,
            accent = accent
        )
        if (showTomorrow) {
            bindCourseList(
                context = context,
                views = views,
                widgetId = widgetId,
                listId = R.id.widget_tomorrow_list,
                emptyId = R.id.widget_tomorrow_empty,
                dayOffset = 1,
                widthMode = widthMode,
                heightMode = heightMode,
                dayPrefix = if (useDayPrefix) "明日" else null,
                schedule = tomorrowSchedule,
                accent = accent
            )
        }

        val openApp = PendingIntent.getActivity(
            context,
            widgetId,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_header, openApp)
        views.setOnClickPendingIntent(R.id.widget_today_empty, openApp)
        views.setOnClickPendingIntent(R.id.widget_tomorrow_empty, openApp)
        return views
    }

    private fun bindCourseList(
        context: Context,
        views: RemoteViews,
        widgetId: Int,
        listId: Int,
        emptyId: Int,
        dayOffset: Int,
        widthMode: WidgetWidthMode,
        heightMode: WidgetHeightMode,
        dayPrefix: String?,
        schedule: WidgetDaySchedule?,
        accent: ThemeAccent
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            bindModernCollection(context, views, listId, schedule, widthMode, heightMode, dayPrefix, accent)
        } else {
            bindLegacyCollection(context, views, widgetId, listId, dayOffset, widthMode, heightMode)
        }
        views.setEmptyView(listId, emptyId)
        val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val template = PendingIntent.getActivity(
            context,
            widgetId * 10 + dayOffset + 1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag
        )
        views.setPendingIntentTemplate(listId, template)
    }

    @Suppress("DEPRECATION")
    private fun bindLegacyCollection(
        context: Context,
        views: RemoteViews,
        widgetId: Int,
        listId: Int,
        dayOffset: Int,
        widthMode: WidgetWidthMode,
        heightMode: WidgetHeightMode
    ) {
        val adapterIntent = Intent(context, CourseWidgetRemoteViewsService::class.java).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            putExtra(EXTRA_DAY_OFFSET, dayOffset)
            putExtra(EXTRA_WIDTH_MODE, widthMode.name)
            putExtra(EXTRA_HEIGHT_MODE, heightMode.name)
            // 变体随 Intent 明确传给服务，服务据此选条目布局，不猜全局状态。
            putExtra(EXTRA_VARIANT, variant.tag)
            data = "jaysay://widget/$widgetId/day/$dayOffset/${widthMode.name}/${heightMode.name}/${variant.tag}".toUri()
        }
        views.setRemoteAdapter(listId, adapterIntent)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun bindModernCollection(
        context: Context,
        views: RemoteViews,
        listId: Int,
        schedule: WidgetDaySchedule?,
        widthMode: WidgetWidthMode,
        heightMode: WidgetHeightMode,
        dayPrefix: String?,
        accent: ThemeAccent
    ) {
        val date = schedule?.date ?: LocalDate.now()
        val collection = RemoteViews.RemoteCollectionItems.Builder()
            .setHasStableIds(true)
            .setViewTypeCount(1)
            .apply {
                schedule?.courses.orEmpty().take(MAX_MODERN_COLLECTION_ITEMS).forEach { row ->
                    addItem(
                        row.stableId(date),
                        WidgetCourseItemViews.create(
                            context = context,
                            row = row,
                            widthMode = widthMode,
                            itemLayoutRes = variant.itemLayoutForAccent(accent),
                            accent = accent,
                            heightMode = heightMode,
                            dayPrefix = dayPrefix
                        )
                    )
                }
            }
            .build()
        views.setRemoteAdapter(listId, collection)
    }

    @Suppress("DEPRECATION")
    private fun notifyLegacyCollectionChanged(
        manager: AppWidgetManager,
        widgetId: Int,
        listId: Int
    ) {
        manager.notifyAppWidgetViewDataChanged(widgetId, listId)
    }

    private fun dpToPx(context: Context, dp: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            context.resources.displayMetrics
        ).roundToInt()

    companion object {
        const val ACTION_UPDATE = "com.jaysay.coursetable.action.WIDGET_UPDATE"
        const val EXTRA_DAY_OFFSET = "widget_day_offset"
        const val EXTRA_WIDTH_MODE = "widget_width_mode"
        const val EXTRA_HEIGHT_MODE = "widget_height_mode"

        /** 材质变体标记（见 [WidgetVariant.tag]），传给集合服务选条目布局。 */
        const val EXTRA_VARIANT = "widget_variant"
        private const val MAX_MODERN_COLLECTION_ITEMS = 24
        private const val REFRESH_REQUEST_CODE = 28_001
        private val REFRESH_ACTIONS = setOf(
            ACTION_UPDATE,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED
        )

        /** 供主应用在数据变化后定向刷新小组件；一次覆盖全部材质变体。 */
        fun requestUpdate(context: Context) = CourseWidgetProviders.requestUpdate(context)

        /** 任意材质变体的小组件存在于桌面；主应用可用它替代只查单个 Provider 的判断。 */
        fun anyWidgetPresent(context: Context): Boolean = CourseWidgetProviders.anyWidgetPresent(context)

        /** 在下一次上课、下课或跨日边界刷新；闹钟按 Provider 分别登记，互不干扰。 */
        private fun scheduleNextRefresh(context: Context, agenda: TodayAgenda?, provider: Class<*>) {
            val now = LocalDateTime.now()
            val transitionMinute = when (agenda?.phase) {
                TodayAgendaPhase.BEFORE_FIRST, TodayAgendaPhase.BETWEEN_CLASSES -> agenda.next?.startMinute
                TodayAgendaPhase.IN_CLASS -> agenda.current?.endMinute
                else -> null
            }
            val target = transitionMinute?.let {
                now.toLocalDate().atStartOfDay().plusMinutes(it.toLong()).plusSeconds(2)
            }?.takeIf { it.isAfter(now) }
                ?: now.toLocalDate().plusDays(1).atStartOfDay().plusSeconds(2)
            val pending = refreshPendingIntent(context, PendingIntent.FLAG_UPDATE_CURRENT, provider) ?: return
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            alarmManager.cancel(pending)
            val triggerAt = target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            // 有精确闹钟能力时用精确调度，跨日/上课下课边界刷新更准时；
            // 否则退回非精确调度（系统仍会在 Doze 维护窗口内尽量触发）。
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }

        private fun cancelScheduledRefresh(context: Context, provider: Class<*>) {
            val pending = refreshPendingIntent(context, PendingIntent.FLAG_NO_CREATE, provider) ?: return
            context.getSystemService(AlarmManager::class.java).cancel(pending)
            pending.cancel()
        }

        private fun refreshPendingIntent(context: Context, flags: Int, provider: Class<*>): PendingIntent? =
            PendingIntent.getBroadcast(
                context,
                REFRESH_REQUEST_CODE,
                Intent(context, provider).setAction(ACTION_UPDATE),
                flags or PendingIntent.FLAG_IMMUTABLE
            )
    }
}
