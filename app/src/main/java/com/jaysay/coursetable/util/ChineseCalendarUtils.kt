package com.jaysay.coursetable.util

import android.icu.util.ChineseCalendar
import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/** 月视图使用的轻量农历/节日格式化，不引入第三方历法库。 */
@Immutable
data class ChineseCalendarLabel(val lunar: String, val holiday: String? = null)

object ChineseCalendarUtils {
    private val lunarMonthNames = arrayOf("正月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "冬月", "腊月")
    private val lunarDayNames = arrayOf("初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十", "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十", "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十")
    private val calendarThreadLocal = ThreadLocal<Pair<ZoneId, ChineseCalendar>>()
    private val labelCache = ConcurrentHashMap<Pair<ZoneId, LocalDate>, ChineseCalendarLabel>()
    private const val MAX_CACHE_ENTRIES = 1024

    fun label(date: LocalDate): ChineseCalendarLabel = label(date, ZoneId.systemDefault())

    internal fun label(date: LocalDate, zone: ZoneId): ChineseCalendarLabel {
        val key = zone to date
        labelCache[key]?.let { return it }
        // ICU 日历持有创建时的时区。切换时区后，日期转毫秒与反解必须使用同一时区。
        val millis = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val calendar = calendarThreadLocal.get()?.takeIf { it.first == zone }?.second
            ?: ChineseCalendar(android.icu.util.TimeZone.getTimeZone(zone.id)).also {
                calendarThreadLocal.set(zone to it)
            }
        calendar.timeInMillis = millis
        val month = (calendar.get(ChineseCalendar.MONTH) + 1).coerceIn(1, 12)
        val day = calendar.get(ChineseCalendar.DAY_OF_MONTH).coerceIn(1, lunarDayNames.size)
        // 常见日历写法：每月初一显示月份，其余日期只显示日名，窄格里也能完整读出。
        val lunar = if (day == 1) lunarMonthNames[month - 1] else lunarDayNames[day - 1]
        val computed = ChineseCalendarLabel(lunar, holidayOf(date, month, day))
        if (labelCache.size >= MAX_CACHE_ENTRIES) labelCache.clear()
        labelCache[key] = computed
        return computed
    }

    private fun holidayOf(date: LocalDate, lunarMonth: Int, lunarDay: Int): String? {
        val solar = "${date.monthValue.toString().padStart(2, '0')}-${date.dayOfMonth.toString().padStart(2, '0')}"
        return when (solar) {
            "01-01" -> "元旦"
            "04-04", "04-05" -> "清明"
            "05-01" -> "劳动节"
            "10-01" -> "国庆节"
            else -> when (lunarMonth to lunarDay) {
                1 to 1 -> "春节"
                1 to 15 -> "元宵"
                5 to 5 -> "端午"
                7 to 7 -> "七夕"
                8 to 15 -> "中秋"
                9 to 9 -> "重阳"
                12 to 8 -> "腊八"
                12 to 23 -> "小年"
                else -> null
            }
        }
    }
}
