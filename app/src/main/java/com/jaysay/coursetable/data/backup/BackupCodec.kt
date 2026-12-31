package com.jaysay.coursetable.data.backup

import com.jaysay.coursetable.data.preferences.AppPreferences
import com.jaysay.coursetable.data.preferences.ThemeMode
import com.jaysay.coursetable.data.preferences.ThemeAccent
import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.repository.TableData
import com.jaysay.coursetable.data.repository.TableDataJson
import org.json.JSONObject
import java.time.Instant

data class BackupData(
    val tables: List<TableData>,
    val preferences: AppPreferences
)

/** 可移植备份格式。不写入设备名、文件路径或应用内部标识。 */
object BackupCodec {
    private const val FORMAT = "jaysay-course-table-backup"
    private const val SCHEMA_VERSION = 1
    private const val MAX_TABLES = 50
    private const val MAX_COURSES = 20_000
    const val MAX_BYTES = 10 * 1024 * 1024

    private fun sanitize(index: Int, table: TableData): TableData {
        val ids = mutableMapOf<String, String>()
        fun alias(id: String) = ids.getOrPut(id) { "sanitized-$index-${ids.size}" }
        fun clean(course: Course) = course.copy(
            courseId = "", classNumber = "", department = "", teacher = "", classroom = "",
            notes = "", seriesId = alias(course.seriesKey), assessmentMethod = "",
            courseCategory = "", courseType = ""
        )
        return table.copy(
            name = "课表${index + 1}", weekLabels = emptyMap(), courses = table.courses.map(::clean),
            dateExceptions = table.dateExceptions.mapIndexed { position, entry ->
                entry.copy(id = "event-$index-$position", title = "",
                    courseSeriesKey = entry.courseSeriesKey?.let(::alias),
                    makeupCourse = entry.makeupCourse?.let(::clean))
            }
        )
    }

    fun encode(data: BackupData, sanitized: Boolean = false): String {
        require(data.tables.size in 1..MAX_TABLES) { "备份中的课表数量无效" }
        require(data.tables.sumOf { it.courses.size.toLong() } <= MAX_COURSES) { "备份中的课程数量过多" }
        val tables = if (sanitized) data.tables.mapIndexed(::sanitize) else data.tables

        return JSONObject()
            .put("format", FORMAT)
            .put("schemaVersion", SCHEMA_VERSION)
            .put("createdAt", Instant.now().toString())
            .put("sanitized", sanitized)
            .put("preferences", JSONObject()
                .put("themeMode", data.preferences.themeMode.name)
                .put("activeTableIndex", data.preferences.activeTableIndex)
                .put("reminderEnabled", data.preferences.reminderEnabled)
                .put("reminderMinutes", data.preferences.reminderMinutes)
                .put("highContrast", data.preferences.highContrast)
                .put("weekCardCompactInfo", data.preferences.weekCardCompactInfo)
                .put("themeAccent", data.preferences.themeAccent.name)
                .put("hideTimeSlots", data.preferences.hideTimeSlots)
                .put("customBackgroundOverlayEnabled", data.preferences.customBackgroundOverlayEnabled))
            .put("tables", TableDataJson.toJson(tables))
            .toString().also { text ->
                require(text.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "备份文件过大" }
                if (!sanitized) {
                    val restored = decode(text)
                    require(restored.tables == TableDataJson.normalize(tables)) { "备份回读校验失败" }
                }
            }
    }

    fun decode(text: String): BackupData {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "备份文件过大" }
        val root = JSONObject(text)
        require(root.optString("format") == FORMAT) { "不是 JaySay 课表备份" }
        require(root.optInt("schemaVersion", -1) == SCHEMA_VERSION) { "暂不支持此备份版本" }
        require(!root.optBoolean("sanitized", false)) { "脱敏副本仅用于分享，不能恢复" }

        val tablesArray = root.optJSONArray("tables") ?: error("备份缺少课表数据")
        require(tablesArray.length() in 1..MAX_TABLES) { "备份中的课表数量无效" }
        require((0 until tablesArray.length()).sumOf {
            tablesArray.getJSONObject(it).optJSONArray("courses")?.length()?.toLong() ?: 0L
        } <= MAX_COURSES) { "备份中的课程数量过多" }
        val tables = TableDataJson.fromJson(tablesArray, requireEveryRowValid = true)
        require(tables.all { table -> table.dateExceptions.all { entry ->
            entry.makeupCourse?.let { course ->
                course.courseName.isNotBlank() && course.dayOfWeek in 1..7 &&
                    course.startPeriod in 1..30 && course.endPeriod in course.startPeriod..30 &&
                    course.weeks.all { it in 1..30 }
            } != false
        } }) { "备份中存在损坏的补课" }

        val prefsJson = root.optJSONObject("preferences") ?: JSONObject()
        val theme = runCatching { ThemeMode.valueOf(prefsJson.optString("themeMode")) }
            .getOrDefault(ThemeMode.SYSTEM)
        val activeIndex = prefsJson.optInt("activeTableIndex", 0).coerceIn(tables.indices)
            .takeUnless { tables[it].archived } ?: tables.indexOfFirst { !it.archived }
        return BackupData(
            tables,
            AppPreferences(
                themeMode = theme,
                activeTableIndex = activeIndex,
                reminderEnabled = prefsJson.optBoolean("reminderEnabled", false),
                reminderMinutes = prefsJson.optInt("reminderMinutes", 10).coerceIn(1, 60),
                highContrast = prefsJson.optBoolean("highContrast", false),
                weekCardCompactInfo = prefsJson.optBoolean("weekCardCompactInfo", false),
                themeAccent = runCatching { ThemeAccent.valueOf(prefsJson.optString("themeAccent")) }
                    .getOrDefault(ThemeAccent.TEAL),
                hideTimeSlots = prefsJson.optBoolean("hideTimeSlots", false),
                customBackgroundOverlayEnabled = prefsJson.optBoolean("customBackgroundOverlayEnabled", true)
            )
        )
    }
}
