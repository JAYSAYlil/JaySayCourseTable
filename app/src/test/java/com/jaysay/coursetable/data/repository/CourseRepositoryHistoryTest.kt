package com.jaysay.coursetable.data.repository

import com.jaysay.coursetable.data.history.CourseSnapshotDiff
import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.data.storage.DataCorruptionException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.file.Files

class CourseRepositoryHistoryTest {
    @Test
    fun automaticallySnapshotsOldStateAndRestoresIt() = runBlocking {
        val filesDir = Files.createTempDirectory("course-repository-history").toFile()
        val repository = CourseRepository(filesDir)
        val original = listOf(table(course("math", "高等数学", "A101")))
        val changed = listOf(
            table(
                course("math", "高等数学", "A202"),
                course("english", "大学英语", "B101")
            )
        )

        repository.saveAllTables(original)
        assertEquals(0, repository.listSnapshots().size)
        repository.saveAllTables(changed)

        val snapshot = repository.listSnapshots().single()
        assertEquals(1, snapshot.courseCount)
        assertEquals(
            CourseSnapshotDiff(addedCourses = 0, modifiedCourses = 1, deletedCourses = 1),
            repository.previewSnapshot(snapshot.id)
        )

        assertEquals(original, repository.restoreSnapshot(snapshot.id))
        assertEquals(original, repository.loadAllTables())
        assertEquals(2, repository.listSnapshots().size)
    }

    @Test
    fun savingUnchangedStateDoesNotCreateRedundantSnapshot() = runBlocking {
        val filesDir = Files.createTempDirectory("course-repository-noop").toFile()
        val repository = CourseRepository(filesDir)
        val tables = listOf(table(course("math", "高等数学", "A101")))

        repository.saveAllTables(tables)
        repository.saveAllTables(tables)

        assertEquals(0, repository.listSnapshots().size)
    }

    @Test
    fun viewModeOnlyChangePersistsWithoutCourseSnapshot() = runBlocking {
        val filesDir = Files.createTempDirectory("course-repository-viewmode").toFile()
        val repository = CourseRepository(filesDir)
        val courses = listOf(course("math", "高等数学", "A101"))
        val base = table(*courses.toTypedArray())

        repository.saveAllTables(listOf(base.copy(viewMode = ScheduleViewMode.WEEK)))
        // 纯展示偏好变化：持久化生效（重启后保留），但不产生课程历史快照。
        repository.saveAllTables(listOf(base.copy(viewMode = ScheduleViewMode.DAY)))
        assertEquals(ScheduleViewMode.DAY, repository.loadAllTables().single().viewMode)
        assertEquals(0, repository.listSnapshots().size)

        // 真实课程变化仍然照常快照。
        repository.saveAllTables(listOf(base.copy(viewMode = ScheduleViewMode.DAY, courses = courses + course("eng", "大学英语", "B202"))))
        assertEquals(1, repository.listSnapshots().size)
    }

    @Test
    fun snapshotsAndRestoresLegacyTopLevelArrayJson() = runBlocking {
        val filesDir = Files.createTempDirectory("course-repository-legacy").toFile()
        val legacy = listOf(table(course("legacy", "旧课程", "旧教室")))
        filesDir.resolve("tables.json").writeText(TableDataJson.toJson(legacy).toString(), Charsets.UTF_8)
        val repository = CourseRepository(filesDir)

        repository.saveAllTables(listOf(table(course("new", "新课程", "新教室"))))
        val snapshot = repository.listSnapshots().single()
        repository.restoreSnapshot(snapshot.id)

        assertEquals(legacy, repository.loadAllTables())
    }

    @Test
    fun ordinarySaveDoesNotOverwriteCorruptProtectedData() {
        val filesDir = Files.createTempDirectory("course-repository-protection").toFile()
        filesDir.resolve("tables.json").writeText("broken-primary", Charsets.UTF_8)
        filesDir.resolve("tables.json.bak").writeText("broken-backup", Charsets.UTF_8)
        val repository = CourseRepository(filesDir)

        assertThrows(DataCorruptionException::class.java) {
            runBlocking { repository.saveAllTables(listOf(table(course("new", "新课程", "教室")))) }
        }
        assertEquals("broken-primary", filesDir.resolve("tables.json").readText(Charsets.UTF_8))
        assertEquals("broken-backup", filesDir.resolve("tables.json.bak").readText(Charsets.UTF_8))
        assertEquals(emptyList<Any>(), filesDir.resolve("course_history").listFiles().orEmpty().toList())
    }

    @Test
    fun validatedHistoryRestoreCanRecoverCorruptPrimaryAndBackup() = runBlocking {
        val filesDir = Files.createTempDirectory("course-repository-recovery").toFile()
        val repository = CourseRepository(filesDir)
        val original = listOf(table(course("math", "高等数学", "A101")))
        repository.saveAllTables(original)
        repository.saveAllTables(listOf(table(course("english", "大学英语", "B101"))))
        val snapshot = repository.listSnapshots().single()
        filesDir.resolve("tables.json").writeText("broken-primary", Charsets.UTF_8)
        filesDir.resolve("tables.json.bak").writeText("broken-backup", Charsets.UTF_8)

        assertEquals(true, repository.previewSnapshot(snapshot.id).currentUnavailable)
        repository.restoreSnapshot(snapshot.id)

        assertEquals(original, repository.loadAllTables())
    }

    private fun table(vararg courses: Course) = TableData.placeholder().copy(
        semesterStart = "2026-08-31",
        courses = courses.toList()
    )

    private fun course(seriesId: String, name: String, classroom: String) = Course(
        courseId = seriesId,
        courseName = name,
        classNumber = "",
        department = "",
        credits = 0f,
        weeks = listOf(1, 2),
        dayOfWeek = 1,
        startPeriod = 1,
        endPeriod = 2,
        teacher = "教师",
        classroom = classroom,
        courseType = "",
        courseCategory = "",
        isOnline = false,
        assessmentMethod = "",
        seriesId = seriesId
    )

    @Test fun failedSecondFileAndInterruptedCommitRecoverOldPair() = runBlocking {
        val dir = Files.createTempDirectory("pair").toFile()
        val repo = CourseRepository(dir)
        val old = listOf(table(course("math", "Math", "101")))
        repo.saveAllTables(old)
        val bytes = dir.resolve("tables.json").readBytes()
        dir.resolve("preferences.json.tmp").mkdir()
        assertThrows(java.io.IOException::class.java) {
            runBlocking { repo.saveTogether(listOf(table()), com.jaysay.coursetable.data.preferences.AppPreferences()) }
        }
        assertEquals(old, repo.loadAllTables())
        dir.resolve("tables.json.rollback").writeBytes(bytes)
        dir.resolve(".paired-write").writeText("1000")
        dir.resolve("tables.json").writeText("incomplete")
        dir.resolve("preferences.json").writeText("incomplete")
        assertEquals(old, CourseRepository(dir).loadAllTables())
        assertEquals(false, dir.resolve("preferences.json").exists())
    }

    @Test fun cacheInvalidatesWhenDiskFileIsModifiedOrCorruptedExternally() = runBlocking {
        val dir = Files.createTempDirectory("repo-cache-invalidate").toFile()
        val repo = CourseRepository(dir)
        val base = table(course("math", "高等数学", "A101"))
        repo.saveAllTables(listOf(base.copy(viewMode = ScheduleViewMode.WEEK)))
        // 连续切换视图模式命中内存缓存，仍不产生冗余历史快照
        repo.saveAllTables(listOf(base.copy(viewMode = ScheduleViewMode.DAY)))
        repo.saveAllTables(listOf(base.copy(viewMode = ScheduleViewMode.MONTH)))
        assertEquals(ScheduleViewMode.MONTH, repo.loadAllTables().single().viewMode)
        assertEquals(0, repo.listSnapshots().size)

        // 外部直接破坏主文件和备份后，缓存必须失效并触发只读保护，而不是继续命中旧缓存
        dir.resolve("tables.json").writeText("corrupted-primary", Charsets.UTF_8)
        dir.resolve("tables.json.bak").writeText("corrupted-backup", Charsets.UTF_8)
        assertThrows(DataCorruptionException::class.java) {
            runBlocking { repo.saveAllTables(listOf(base.copy(viewMode = ScheduleViewMode.WEEK))) }
        }
        assertEquals("corrupted-primary", dir.resolve("tables.json").readText(Charsets.UTF_8))
    }

    @Test fun concurrentReadersNeverSeeAnActiveIndexFromAnotherCommit() = runBlocking {
        val dir = Files.createTempDirectory("pair-reader").toFile()
        val repo = CourseRepository(dir)
        val a = table(course("a","A","101"))
        val b = table(course("b","B","102"))
        suspend fun save(index: Int) = repo.saveTogether(if (index == 0) listOf(a,b) else listOf(b,a),
            com.jaysay.coursetable.data.preferences.AppPreferences(activeTableIndex = index))
        save(0)
        val reader = CourseRepository(dir)
        val writes = async(kotlinx.coroutines.Dispatchers.IO) { repeat(8) { save(it % 2) } }
        repeat(24) {
            val (tables, prefs) = reader.loadPair()
            assertEquals(a, tables[prefs.activeTableIndex])
        }
        writes.await()
        assertEquals(listOf(b, a), reader.loadAllTables())
    }

    @Test fun pairedCommitReturnsExactlyTheNormalizedTablesStoredOnDisk() = runBlocking {
        val dir = Files.createTempDirectory("repo-pair-normalized").toFile()
        val input = table(course("a", "A", "101")).copy(semesterStart = "2026-09-02")
        val repo = CourseRepository(dir)
        val committed = repo.saveTogether(listOf(input), com.jaysay.coursetable.data.preferences.AppPreferences())
        assertEquals("2026-08-31", committed.single().semesterStart)
        assertEquals(committed, repo.loadAllTables())
        assertEquals(committed, CourseRepository(dir).loadAllTables())
    }

    @Test fun recoveredRawAndRestoredContentReplaceThePreviousCache() = runBlocking {
        val dir = Files.createTempDirectory("repo-cache-recovery").toFile()
        val repo = CourseRepository(dir)
        val first = listOf(table(course("a", "A", "101")))
        val second = listOf(table(course("b", "B", "102")))
        repo.saveAllTables(first)
        repo.saveAllTables(second)
        dir.resolve("tables.json").writeText("broken")
        assertEquals(first, repo.loadAllTables())
        repo.restoreValidatedTables(second)
        assertEquals(second, repo.loadAllTables())
        val id = repo.listSnapshots().first { repo.snapshotTables(it.id) == first }.id
        repo.restoreSnapshot(id)
        assertEquals(first, repo.loadAllTables())
        assertEquals(first, CourseRepository(dir).loadAllTables())
    }
}
