package com.jaysay.coursetable.data.preferences

import android.content.Context
import androidx.compose.runtime.Immutable
import com.jaysay.coursetable.data.storage.AtomicFileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

@Immutable
data class PeriodTime(val start: String, val end: String)

fun defaultPeriodTimes() = listOf(
    PeriodTime("08:00", "08:45"), PeriodTime("08:55", "09:40"),
    PeriodTime("10:10", "10:55"), PeriodTime("11:05", "11:50"),
    PeriodTime("14:30", "15:15"), PeriodTime("15:25", "16:10"),
    PeriodTime("16:20", "17:05"), PeriodTime("17:15", "18:00"),
    PeriodTime("18:40", "19:25"), PeriodTime("19:35", "20:20"),
    PeriodTime("20:30", "21:15"), PeriodTime("21:15", "22:00")
)

enum class ThemeMode { LIGHT, DARK, SYSTEM }

/** 应用强调色。只影响品牌色（按钮、选中态、时间轴等），不影响课程卡片配色与数据。 */
enum class ThemeAccent { TEAL, BLUE, INDIGO, VIOLET, PINK, ORANGE, GREEN, GRAPHITE }

/** 全局设置只保存真正跨课表的状态；学期与节次属于各自课表。 */
@Immutable
data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val activeTableIndex: Int = 0,
    /** 是否启用上课提醒。 */
    val reminderEnabled: Boolean = false,
    /** 上课前提前提醒分钟数（5/10/15/30）。 */
    val reminderMinutes: Int = 10,
    val highContrast: Boolean = false,
    /** 启动时向用户选择的位置静默写入完整备份（SAF 持久化 URI）。 */
    val autoBackupEnabled: Boolean = false,
    val autoBackupUri: String = "",
    /** 0 表示使用默认背景；正数同时用作图片缓存刷新标记。 */
    val customBackgroundRevision: Long = 0L,
    /** 自定义背景上是否叠加全屏可读遮罩；旧版数据默认开启以保持原显示效果。 */
    val customBackgroundOverlayEnabled: Boolean = true,
    /**
     * 周视图课程卡片是否精简为“课程名 + 教室”（教师进入详情查看）。
     * 默认关闭以保持既有完整信息习惯；开启后仍由宽度密度自动降级兜底。
     */
    val weekCardCompactInfo: Boolean = false,
    /** 应用强调色；未知值在读取时回落到青绿。 */
    val themeAccent: ThemeAccent = ThemeAccent.TEAL,
    /** 开启后课表左侧栏只显示节数、不显示上课时间，栏位更窄，课程区域更宽。 */
    val hideTimeSlots: Boolean = false
) {
    companion object {
        fun defaultPeriods() = defaultPeriodTimes()
    }
}

class PreferencesManager internal constructor(private val dir: File) {
    constructor(context: Context) : this(context.filesDir)
    private val store = AtomicFileStore(File(dir, "preferences.json"))

    suspend fun load(): AppPreferences = withContext(Dispatchers.IO) {
        com.jaysay.coursetable.data.storage.DataFiles.access(dir) { readLocked() }
    }

    internal fun readLocked(): AppPreferences = store.read(::parse) ?: AppPreferences()

    suspend fun save(prefs: AppPreferences) = withContext(Dispatchers.IO) {
        com.jaysay.coursetable.data.storage.DataFiles.access(dir) { writeLocked(prefs) }
    }

    internal fun writeLocked(prefs: AppPreferences) {
        val obj = JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("themeMode", prefs.themeMode.name)
            .put("activeTableIndex", prefs.activeTableIndex.coerceAtLeast(0))
            .put("reminderEnabled", prefs.reminderEnabled)
            .put("reminderMinutes", prefs.reminderMinutes.coerceIn(1, 60))
            .put("highContrast", prefs.highContrast)
            .put("autoBackupEnabled", prefs.autoBackupEnabled)
            .put("autoBackupUri", prefs.autoBackupUri)
            .put("customBackgroundRevision", prefs.customBackgroundRevision.coerceAtLeast(0L))
            .put("customBackgroundOverlayEnabled", prefs.customBackgroundOverlayEnabled)
            .put("weekCardCompactInfo", prefs.weekCardCompactInfo)
            .put("themeAccent", prefs.themeAccent.name)
            .put("hideTimeSlots", prefs.hideTimeSlots)
        store.write(obj.toString(2))
    }

    private fun parse(text: String): AppPreferences {
        val obj = JSONObject(text)
        val theme = runCatching { ThemeMode.valueOf(obj.optString("themeMode")) }
            .getOrDefault(ThemeMode.SYSTEM)
        return AppPreferences(
            themeMode = theme,
            activeTableIndex = obj.optInt("activeTableIndex", 0).coerceAtLeast(0),
            reminderEnabled = obj.optBoolean("reminderEnabled", false),
            reminderMinutes = obj.optInt("reminderMinutes", 10).coerceIn(1, 60),
            highContrast = obj.optBoolean("highContrast", false),
            autoBackupEnabled = obj.optBoolean("autoBackupEnabled", false),
            autoBackupUri = obj.optString("autoBackupUri"),
            customBackgroundRevision = obj.optLong("customBackgroundRevision", 0L).coerceAtLeast(0L),
            customBackgroundOverlayEnabled = obj.optBoolean("customBackgroundOverlayEnabled", true),
            weekCardCompactInfo = obj.optBoolean("weekCardCompactInfo", false),
            themeAccent = runCatching { ThemeAccent.valueOf(obj.optString("themeAccent")) }
                .getOrDefault(ThemeAccent.TEAL),
            hideTimeSlots = obj.optBoolean("hideTimeSlots", false)
        )
    }

    private companion object {
        const val SCHEMA_VERSION = 4
    }
}
