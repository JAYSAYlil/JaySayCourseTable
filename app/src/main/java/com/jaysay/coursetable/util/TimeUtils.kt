
package com.jaysay.coursetable.util

import java.time.LocalDate
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.DecimalStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object TimeUtils {
    private val INVALID_DATE_SENTINEL = Any()
    private val semesterStartCache = ConcurrentHashMap<String, Any>()
    private val refDateFormatterCache = ConcurrentHashMap<Locale, DateTimeFormatter>()
    private val fallbackSemesterDate = LocalDate.of(2026, 2, 23)
    private const val MAX_CACHE_SIZE = 64

    /** 课表周统一从周一开始；用于兼容旧版曾保存的周中“开学日期”。 */
    fun weekStart(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun currentWeekStartDate(): String = weekStart(LocalDate.now()).toString()

    /** 解析并归一化学期起点；非法日期返回 null。 */
    fun semesterWeekStartOrNull(value: String): LocalDate? {
        val cached = semesterStartCache[value]
        if (cached != null) return cached as? LocalDate
        val parsed = try {
            weekStart(LocalDate.parse(value))
        } catch (_: DateTimeParseException) {
            null
        }
        if (semesterStartCache.size >= MAX_CACHE_SIZE) semesterStartCache.clear()
        semesterStartCache[value] = parsed ?: INVALID_DATE_SENTINEL
        return parsed
    }

    /** 某学期周次、星期对应的自然日。 */
    fun semesterDateOrNull(semesterStart: String, week: Int, dayOfWeek: Int): LocalDate? {
        if (week < 1 || dayOfWeek !in 1..7) return null
        return semesterWeekStartOrNull(semesterStart)
            ?.plusDays((week - 1L) * 7L + dayOfWeek - 1L)
    }

    /**
     * 解析 "HH:mm" 为当天分钟数；非法输入返回 null。
     * 课表网格、今日摘要与详情页共用的唯一时间解析入口。
     */
    fun parseMinuteOfDay(value: String): Int? {
        val parts = value.split(":")
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    /** 把当天分钟数格式化为 "HH:mm"，越界值夹紧到 00:00-23:59。 */
    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val minute = minuteOfDay.coerceIn(0, 23 * 60 + 59)
        return "%02d:%02d".format(minute / 60, minute % 60)
    }

    /**
     * 计算某学期第 [week] 周第 [dayOfWeek] 天的日期并格式化为 "M/d"。
     * 开学日期非法时回退到 2026-02-23（与原实现一致的兜底日期）。
     */
    fun refDate(week: Int, dayOfWeek: Int, semesterStart: String, locale: Locale = Locale.getDefault()): String {
        val date = semesterDateOrNull(semesterStart, week, dayOfWeek)
            ?: fallbackSemesterDate.plusDays((week - 1L) * 7L + dayOfWeek - 1L)
        if (DecimalStyle.of(locale).zeroDigit == '0') {
            return "${date.monthValue}/${date.dayOfMonth}"
        }
        val formatter = refDateFormatterCache.getOrPut(locale) {
            if (refDateFormatterCache.size >= MAX_CACHE_SIZE) refDateFormatterCache.clear()
            DateTimeFormatter.ofPattern("M/d", locale)
        }
        return date.format(formatter)
    }

    /**
     * 某日期相对开学周的自然周序号（不做学期总周数裁剪）。
     * 这是全应用唯一的周次计算公式；开学日期非法或早于开学时返回 null。
     */
    fun semesterWeekOf(semesterStart: String, date: LocalDate): Int? {
        val start = semesterWeekStartOrNull(semesterStart) ?: return null
        val days = ChronoUnit.DAYS.between(start, date)
        if (days < 0) return null
        return (days / 7L + 1L).toInt()
    }

    /** 同 [semesterWeekOf]，但要求结果落在 1..[totalWeeks] 的学期范围内，否则返回 null。 */
    fun semesterWeekOrNull(semesterStart: String, totalWeeks: Int, date: LocalDate): Int? =
        semesterWeekOf(semesterStart, date)?.takeIf { it in 1..totalWeeks }

    /** 根据开学日期计算今天是第几周：学期结束后夹紧到最后一周，非法输入回退第 1 周。 */
    fun todayWeek(semesterStart: String, totalWeeks: Int): Int {
        val safeTotalWeeks = totalWeeks.coerceAtLeast(1)
        return semesterWeekOf(semesterStart, LocalDate.now())?.coerceIn(1, safeTotalWeeks) ?: 1
    }

    private val DAY_OF_WEEK_PATTERN = Regex("^(?:星期|周)?([1-7一二三四五六日天])$")

    /** Parse day string like "星期一" or "周一" to Int 1-7 */
    fun parseDayOfWeekOrNull(dayStr: String): Int? {
        val s = dayStr.trim()
        val token = DAY_OF_WEEK_PATTERN
            .matchEntire(s)?.groupValues?.get(1)?.firstOrNull() ?: return null
        return when (token) {
            '1', '一' -> 1
            '2', '二' -> 2
            '3', '三' -> 3
            '4', '四' -> 4
            '5', '五' -> 5
            '6', '六' -> 6
            '7', '日', '天' -> 7
            else -> null
        }
    }

    /** Parse period string like "第7小节" to Int */
    fun parsePeriodOrNull(periodStr: String): Int? {
        val digits = periodStr.filter { it.isDigit() }
        return digits.toIntOrNull()?.takeIf { it > 0 }
    }

    /** Parse week string to list of week numbers.
     *  Examples: "7-8周", "6周,9周", "2周,4-5周,7周,10周,17周", "1-3周(单),6周", "1-18周".
     *  "(单)" 表示仅单周，"(双)" 表示仅双周。
     */
    fun parseWeeks(weekStr: String): List<Int> {
        val weeks = mutableSetOf<Int>()
        val normalized = weekStr
            .replace('–', '-')
            .replace('—', '-')
            .replace('~', '-')
            .replace('～', '-')
            .replace("至", "-")
        val tokens = normalized.split(",", "，", "、", ";", "；", " ")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (token in tokens) {
            val oddOnly = token.contains("单")
            val evenOnly = token.contains("双")
            val range = token.filter { it.isDigit() || it == '-' }
            if (range.isEmpty()) continue

            val dash = range.indexOf('-')
            val start = if (dash > 0) range.substring(0, dash).toIntOrNull() else range.toIntOrNull()
            val end = if (dash > 0) range.substring(dash + 1).toIntOrNull() ?: start else start
            if (start == null || end == null || end < start) continue

            for (i in start..end.coerceAtMost(99)) {
                if (oddOnly && i % 2 == 0) continue
                if (evenOnly && i % 2 == 1) continue
                weeks.add(i)
            }
        }

        return weeks.sorted()
    }

    /** Get day name in Chinese */
    fun getDayName(dayOfWeek: Int): String {
        return when (dayOfWeek) {
            1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"
            5 -> "周五"; 6 -> "周六"; 7 -> "周日"
            else -> ""
        }
    }

    /** Format period range for display */
    fun formatPeriodRange(start: Int, end: Int): String {
        return if (start == end) "第${start}节" else "第${start}-${end}节"
    }

    /** Format weeks for display */
    fun formatWeeks(weeks: List<Int>): String {
        val normalized = weeks.filter { it > 0 }.distinct().sorted()
        if (normalized.isEmpty()) return ""
        val ranges = mutableListOf<String>()
        var start = normalized[0]
        var end = normalized[0]
        for (i in 1 until normalized.size) {
            if (normalized[i] == end + 1) {
                end = normalized[i]
            } else {
                ranges.add(if (start == end) "${start}周" else "${start}-${end}周")
                start = normalized[i]
                end = normalized[i]
            }
        }
        ranges.add(if (start == end) "${start}周" else "${start}-${end}周")
        return ranges.joinToString("，")
    }
}
