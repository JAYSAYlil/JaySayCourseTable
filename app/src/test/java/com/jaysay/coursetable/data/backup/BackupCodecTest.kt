package com.jaysay.coursetable.data.backup

import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.data.preferences.AppPreferences
import com.jaysay.coursetable.data.preferences.ThemeMode
import com.jaysay.coursetable.data.repository.TableData
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    @Test
    fun fullBackupRoundTripPreservesAllUserData() {
        val original = BackupData(
            tables = listOf(TableData("我的课表", listOf(course()), viewMode = ScheduleViewMode.WORK_WEEK)),
            preferences = AppPreferences(
                themeMode = ThemeMode.DARK,
                themeAccent = com.jaysay.coursetable.data.preferences.ThemeAccent.BLUE,
                weekCardCompactInfo = true,
                hideTimeSlots = true,
                activeTableIndex = 0,
                customBackgroundOverlayEnabled = false
            )
        )

        val restored = BackupCodec.decode(BackupCodec.encode(original))

        assertEquals(original, restored)
    }

    @Test
    fun sanitizedCopyRemovesPrivateFieldsAndCannotBeRestored() {
        val json = BackupCodec.encode(
            BackupData(listOf(TableData("分享", listOf(course()))), AppPreferences()),
            sanitized = true
        )

        val root = JSONObject(json)
        assertTrue(root.getBoolean("sanitized"))
        val sanitizedCourse = root.getJSONArray("tables").getJSONObject(0)
            .getJSONArray("courses").getJSONObject(0)
        listOf("courseId", "classNumber", "department", "teacher", "classroom", "notes").forEach {
            assertEquals("Sanitized field $it was not cleared", "", sanitizedCourse.optString(it))
        }
        listOf("教师甲", "教室A", "私人备注", "学院", "C001").forEach {
            assertFalse("Sanitized JSON leaked $it", json.contains(it))
        }
        assertEquals("sanitized-0-0", sanitizedCourse.getString("seriesId"))
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(json) }
    }

    @Test
    fun damagedBackupIsRejectedInsteadOfPartiallyReplacingData() {
        val valid = BackupCodec.encode(
            BackupData(listOf(TableData("课表", listOf(course()))), AppPreferences())
        )
        val root = JSONObject(valid)
        root.getJSONArray("tables").getJSONObject(0)
            .getJSONArray("courses").getJSONObject(0).put("dayOfWeek", 99)

        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(root.toString()) }
    }

    @Test
    fun malformedExcludedWeekIsRejectedInsteadOfSilentlyDropped() {
        val root = JSONObject(
            BackupCodec.encode(
                BackupData(listOf(TableData("课表", listOf(course()))), AppPreferences())
            )
        )
        root.getJSONArray("tables").getJSONObject(0)
            .put("excludedWeeks", org.json.JSONArray().put(3).put("损坏").put(5))

        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(root.toString()) }
    }

    @Test
    fun localBackgroundMarkerAndImageAreNotCarriedByCourseBackups() {
        val source = BackupData(
            listOf(TableData("课表", listOf(course()))),
            AppPreferences(customBackgroundRevision = 123456L)
        )

        val encoded = BackupCodec.encode(source)
        val restored = BackupCodec.decode(encoded)

        assertFalse(encoded.contains("customBackgroundRevision"))
        assertEquals(0L, restored.preferences.customBackgroundRevision)
    }

    @Test
    fun oldBackupWithoutBackgroundOverlayPreferenceKeepsReadableDefault() {
        val root = JSONObject(
            BackupCodec.encode(BackupData(listOf(TableData("课表", listOf(course()))), AppPreferences()))
        )
        root.getJSONObject("preferences").remove("customBackgroundOverlayEnabled")

        val restored = BackupCodec.decode(root.toString())

        assertTrue(restored.preferences.customBackgroundOverlayEnabled)
    }

    private fun course() = Course(
        courseId = "C001",
        courseName = "课程",
        classNumber = "01",
        department = "学院",
        credits = 2f,
        weeks = listOf(1, 2, 3),
        dayOfWeek = 1,
        startPeriod = 1,
        endPeriod = 2,
        teacher = "教师甲",
        classroom = "教室A",
        courseType = "必修",
        courseCategory = "专业",
        isOnline = false,
        assessmentMethod = "考试",
        customColor = 0x123456,
        notes = "私人备注",
        seriesId = "series-1"
    )

    @Test fun sanitizedMakeupAndFreeTextArePrivate() {
        val c = course()
        val item = com.jaysay.coursetable.data.model.ScheduleDateException("private-id", "2026-02-25",
            com.jaysay.coursetable.data.model.ScheduleExceptionType.MAKEUP, c.seriesKey, c, "private-title")
        val table = TableData("private-name", listOf(c), dateExceptions = listOf(item), weekLabels = mapOf(1 to "private-label"))
        val json = BackupCodec.encode(BackupData(listOf(table), AppPreferences()), true)
        listOf("private-", "教师甲", "教室A", "私人备注", "series-1", "C001").forEach { assertFalse(json.contains(it)) }
        val makeup = JSONObject(json).getJSONArray("tables").getJSONObject(0).getJSONArray("dateExceptions").getJSONObject(0)
        assertEquals("sanitized-0-0", makeup.getString("courseSeriesKey"))
        assertEquals("sanitized-0-0", makeup.getJSONObject("makeupCourse").getString("seriesId"))
    }

    @Test fun exportCanAlwaysBeReadAtTableLimit() {
        fun data(size: Int) = BackupData(List(size) { TableData("T", emptyList()) }, AppPreferences())
        assertEquals(50, BackupCodec.decode(BackupCodec.encode(data(50))).tables.size)
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.encode(data(51)) }
    }
}
