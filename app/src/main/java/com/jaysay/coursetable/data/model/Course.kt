
package com.jaysay.coursetable.data.model

import androidx.compose.runtime.Immutable
import java.nio.charset.StandardCharsets
import java.util.UUID
import kotlin.ConsistentCopyVisibility

enum class CourseReminderMode { INHERIT, ENABLED, DISABLED }

@Immutable
data class Course(
    val courseId: String,
    val courseName: String,
    val classNumber: String,
    val department: String,
    val credits: Float,
    val weeks: List<Int>,
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val teacher: String,
    val classroom: String,
    val courseType: String,
    val courseCategory: String,
    val isOnline: Boolean,
    val assessmentMethod: String,
    /** 预设调色板索引；null 表示按课程首次出现顺序自动配色。 */
    val customColor: Int? = null,
    val notes: String = "",        // 备注信息
    /**
     * 同一次课在不同周次拆分后的稳定系列标识。
     * 不参与界面展示；旧数据缺失时会由 [CourseSeriesIds] 自动补齐。
     */
    val seriesId: String = "",
    /** 是否沿用全局提醒、单独开启或单独关闭。 */
    val reminderMode: CourseReminderMode = CourseReminderMode.INHERIT,
    /** 单课提前分钟数；null 表示沿用全局设置。 */
    val reminderMinutesOverride: Int? = null,
    /** 是否在课程结束时再发一条本地通知。 */
    val endReminderEnabled: Boolean = false
) {
    /**
     * 不包含周次和用户自定义字段的稳定身份，用于重复导入时合并周次。
     * 同一门课在不同周次可能带不同的课程号/班号/教师/教室，因此按“课名 + 上课时段”确认是同一门课。
     */
    val importIdentityKey: String = listOf(
        courseName.trim().ifBlank { courseId.trim() },
        dayOfWeek.toString(), startPeriod.toString(), endPeriod.toString()
    ).joinToString("|") { it.lowercase() }

    /** 渲染和配色会高频读取，随不可变课程实例一次计算即可。 */
    val uniqueKey: String =
        "$courseId-$classNumber-$dayOfWeek-$startPeriod-$endPeriod-${weeks.joinToString(",")}"

    /** 系列（同一门课）按课名归组：同一门课在不同周次/不同课程号下仍属于同一门课。 */
    internal val legacySeriesFamilyKey: String =
        courseName.trim().ifBlank { courseId.trim() }.lowercase()

    internal val legacySeriesSlotKey: String =
        listOf(legacySeriesFamilyKey, dayOfWeek.toString(), startPeriod.toString(), endPeriod.toString())
            .joinToString("|")

    /** 用于“应用到全部周”等跨拆分记录操作，不随周次和用户编辑变化。 */
    val seriesKey: String = seriesId.ifBlank { CourseSeriesIds.idForSeed(legacySeriesSlotKey) }

    val periodSpan: Int
        get() = endPeriod - startPeriod + 1

    fun withStableSeriesId(): Course = if (seriesId.isNotBlank()) this else copy(seriesId = seriesKey)

    /**
     * 返回移除指定周次后的课程副本；若所有周次都被移除则返回 null。
     * 用于“仅本周”编辑/删除时拆分课程。
     */
    fun withoutWeeks(weeksToRemove: Set<Int>): Course? {
        val remaining = weeks.filterNot { it in weeksToRemove }
        return if (remaining.isEmpty()) null else copy(weeks = remaining)
    }
}

/** 兼容旧数据：给课程补齐不可读、稳定且不会包含课程隐私文本的系列 ID。 */
object CourseSeriesIds {
    private const val MAX_LEGACY_SPLIT_GROUP = 200

    internal fun idForSeed(seed: String): String = UUID.nameUUIDFromBytes(
        "jaysay-course-series|$seed".toByteArray(StandardCharsets.UTF_8)
    ).toString()

    /**
     * 保证同一门课只有一个系列标识。
     *
     * 同一门课（课名 + 上课星期/节次相同）在不同周次、不同课程号、不同教师或教室下都必须属于同一门课，
     * 否则“应用到全部周”只会改到其中一部分周次，用户看到的就是“同一门课在各周各自为政”。
     * 该重整是幂等的：同一时段的第一条记录成为规范标识。
     */
    fun ensure(courses: List<Course>): List<Course> {
        val assigned = assignMissingSeriesIds(courses)
        if (assigned.size < 2) return assigned
        val canonicalBySlot = HashMap<String, String>(assigned.size)
        return assigned.map { course ->
            val canonical = canonicalBySlot.getOrPut(course.legacySeriesSlotKey) { course.seriesKey }
            if (course.seriesId == canonical) course else course.copy(seriesId = canonical)
        }
    }

    private fun assignMissingSeriesIds(courses: List<Course>): List<Course> {
        if (courses.none { it.seriesId.isBlank() }) return courses

        val legacyIndexes = courses.indices.filter { courses[it].seriesId.isBlank() }
        val parent = IntArray(courses.size) { it }

        fun find(value: Int): Int {
            var current = value
            while (parent[current] != current) {
                parent[current] = parent[parent[current]]
                current = parent[current]
            }
            return current
        }

        fun union(left: Int, right: Int) {
            val leftRoot = find(left)
            val rightRoot = find(right)
            if (leftRoot != rightRoot) parent[rightRoot] = leftRoot
        }

        // 常规旧数据按上课时段线性分组，避免大量课程迁移时做全表平方级比较。
        legacyIndexes.groupBy { courses[it].legacySeriesSlotKey }.values.forEach { indexes ->
            val anchor = indexes.first()
            indexes.drop(1).forEach { union(anchor, it) }
        }

        // 兼容“仅本周”把日期/节次也改掉的旧拆分。超大异常分组只做上面的精确迁移，
        // 防止恶意或损坏备份造成长时间卡顿。
        legacyIndexes.groupBy { index ->
            val course = courses[index]
            listOf(course.legacySeriesFamilyKey, course.teacher.trim(), course.classroom.trim())
                .joinToString("|") { it.lowercase() }
        }.values.filter { it.size <= MAX_LEGACY_SPLIT_GROUP }.forEach { indexes ->
            for (leftPosition in indexes.indices) {
                val leftIndex = indexes[leftPosition]
                val left = courses[leftIndex]
                for (rightPosition in leftPosition + 1 until indexes.size) {
                    val rightIndex = indexes[rightPosition]
                    val right = courses[rightIndex]
                    if (left.legacySeriesSlotKey != right.legacySeriesSlotKey &&
                        left.weeks.none(right.weeks::contains)
                    ) {
                        union(leftIndex, rightIndex)
                    }
                }
            }
        }

        val idByRoot = legacyIndexes.groupBy(::find).mapValues { (_, indexes) ->
            val seed = indexes.map { courses[it].legacySeriesSlotKey }.distinct().sorted().joinToString("||")
            idForSeed(seed)
        }
        return courses.mapIndexed { index, course ->
            if (course.seriesId.isBlank()) course.copy(seriesId = idByRoot.getValue(find(index))) else course
        }
    }
}

/** 集中实现跨周次编辑，避免界面层再次误用包含 weeks 的 uniqueKey。 */
object CourseSeriesOperations {
    fun deleteAll(courses: List<Course>, seriesKey: String): List<Course> =
        courses.filterNot { it.seriesKey == seriesKey }

    fun deleteWeek(courses: List<Course>, seriesKey: String, week: Int): List<Course> =
        deleteWeeksWhere(courses, seriesKey) { it == week }

    /**
     * “删除本周及以后”：只有 [week] 周及其之后的周次被移除，早于 [week] 的周次原样保留
     * （与“应用到本周及以后周次”的保存范围对齐：怎么改，就怎么删）。
     * 记录被摘空时整条移除，因此这门课全部落在 [week] 之后时会整体消失。
     */
    fun deleteFromWeekOnward(courses: List<Course>, seriesKey: String, week: Int): List<Course> =
        deleteWeeksWhere(courses, seriesKey) { it >= week }

    private fun deleteWeeksWhere(
        courses: List<Course>,
        seriesKey: String,
        shouldRemove: (Int) -> Boolean
    ): List<Course> = courses.mapNotNull { course ->
        if (course.seriesKey == seriesKey) {
            course.withoutWeeks(course.weeks.filter(shouldRemove).toSet())
        } else {
            course
        }
    }

    fun replaceAll(courses: List<Course>, seriesKey: String, replacement: Course): List<Course> {
        val firstIndex = courses.indexOfFirst { it.seriesKey == seriesKey }
        if (firstIndex < 0) return courses
        val result = courses.filterNot { it.seriesKey == seriesKey }.toMutableList()
        result.add(firstIndex.coerceAtMost(result.size), replacement.copy(seriesId = seriesKey))
        return result
    }

    /**
     * “仅这一次课”的保存路径（“应用到全部周”关闭时使用）。
     *
     * - [selectedWeeks] 与课程现有周次相同（用户没有动周次）→ 这一次课仍然只落在 [week] 这一周，
     *   其他周次的课程（周次与其它字段）完全不受影响。
     * - 用户改了周次（例如把第 1 周的课改成第 2 周）→ 这一次课整体移动到所选周次，也就是“调课”：
     *   只有它自己离开原来那一周；其它记录一律不动，所以目标周原本那一节仍然保留，
     *   调过去的那一次课会与它并存（时间/节次不同，正是调课要看到的效果）。
     */
    fun replaceCurrentWeekInstance(
        courses: List<Course>,
        seriesKey: String,
        week: Int,
        edited: Course,
        selectedWeeks: Set<Int>,
        existingWeeks: Set<Int>
    ): List<Course> {
        val firstIndex = courses.indexOfFirst { it.seriesKey == seriesKey }
        if (firstIndex < 0) return courses
        val targetWeeks = if (selectedWeeks.isEmpty() || selectedWeeks == existingWeeks) {
            setOf(week)
        } else {
            selectedWeeks
        }
        // 这一次课只从“原来那一周”离开，且不接管目标周：其它记录（含目标周已有的同一门课）保持原样。
        val others = courses.filter { it.seriesKey == seriesKey }.mapNotNull { it.withoutWeeks(setOf(week)) }
        val result = others + edited.copy(weeks = targetWeeks.sorted(), seriesId = seriesKey)
        val remaining = courses.filterNot { it.seriesKey == seriesKey }.toMutableList()
        remaining.addAll(firstIndex.coerceAtMost(remaining.size), result)
        return remaining
    }

    /**
     * “应用到本周及以后周次”的保存路径：只有 [week] 及之后的周次改用 [edited]，
     * 早于 [week] 的周次保持各自原有信息（周次与字段都不动）。
     */
    fun replaceFromWeekOnward(
        courses: List<Course>,
        seriesKey: String,
        week: Int,
        edited: Course,
        selectedWeeks: Set<Int>
    ): List<Course> {
        val firstIndex = courses.indexOfFirst { it.seriesKey == seriesKey }
        if (firstIndex < 0) return courses
        val records = courses.filter { it.seriesKey == seriesKey }
        // 早于本周的周次各自保留；本周及以后的周次从这些记录里摘出来
        val earlier = records.mapNotNull { it.withoutWeeks(it.weeks.filter { current -> current >= week }.toSet()) }
        val onward = selectedWeeks.filter { it >= week }.sorted()
        val result = earlier.toMutableList()
        if (onward.isNotEmpty()) result.add(edited.copy(weeks = onward, seriesId = seriesKey))
        if (result.isEmpty()) return courses
        val remaining = courses.filterNot { it.seriesKey == seriesKey }.toMutableList()
        remaining.addAll(firstIndex.coerceAtMost(remaining.size), result)
        return remaining
    }

}

/**
 * 删除操作的定向撤销快照。只还原被操作的课程系列，并保留撤销前新增或修改的其他课程。
 * 若同一系列在删除后又被用户改动，则拒绝覆盖较新的结果。
 */
@ConsistentCopyVisibility
data class CourseSeriesUndo private constructor(
    private val seriesKey: String,
    private val beforeSeries: List<Course>,
    private val afterSeries: List<Course>,
    private val originalIndex: Int
) {
    fun restore(current: List<Course>): List<Course> {
        val currentSeries = current.filter { it.seriesKey == seriesKey }
        if (currentSeries != afterSeries) return current
        val result = current.filterNot { it.seriesKey == seriesKey }.toMutableList()
        result.addAll(originalIndex.coerceIn(0, result.size), beforeSeries)
        return result
    }

    companion object {
        fun capture(before: List<Course>, after: List<Course>, seriesKey: String) = CourseSeriesUndo(
            seriesKey = seriesKey,
            beforeSeries = before.filter { it.seriesKey == seriesKey },
            afterSeries = after.filter { it.seriesKey == seriesKey },
            originalIndex = before.indexOfFirst { it.seriesKey == seriesKey }.coerceAtLeast(0)
        )
    }
}

data class ImportMergeResult(
    val courses: List<Course>,
    val added: Int,
    val merged: Int,
    val skipped: Int
)

object CourseMerger {
    /**
     * 保留已有课程的备注、颜色等用户编辑，仅将新出现的周次合并进去。
     * 相同课程再次导入不会产生重复卡片。
     */
    fun mergeImported(existing: List<Course>, imported: List<Course>): ImportMergeResult {
        val result = CourseSeriesIds.ensure(existing).toMutableList()
        val indexByIdentity = result.mapIndexed { index, course -> course.importIdentityKey to index }
            .toMap().toMutableMap()
        val knownWeeks = result.groupBy(Course::importIdentityKey)
            .mapValuesTo(mutableMapOf()) { (_, rows) -> rows.flatMap(Course::weeks).toMutableSet() }
        var added = 0
        var merged = 0
        var skipped = 0

        imported.forEach { incoming ->
            val normalizedIncoming = incoming.copy(
                weeks = incoming.weeks.filter { it > 0 }.distinct().sorted()
            ).withStableSeriesId()
            val key = normalizedIncoming.importIdentityKey
            val seen = knownWeeks.getOrPut(key) { mutableSetOf() }
            val fresh = normalizedIncoming.weeks.filter { seen.add(it) }
            if (fresh.isEmpty()) {
                skipped++
                return@forEach
            }
            val existingIndex = indexByIdentity[key]
            if (existingIndex == null) {
                indexByIdentity[normalizedIncoming.importIdentityKey] = result.size
                result.add(normalizedIncoming)
                added++
            } else {
                val current = result[existingIndex]
                result[existingIndex] = current.copy(weeks = (current.weeks + fresh).distinct().sorted())
                merged++
            }
        }

        return ImportMergeResult(result, added, merged, skipped)
    }
}
