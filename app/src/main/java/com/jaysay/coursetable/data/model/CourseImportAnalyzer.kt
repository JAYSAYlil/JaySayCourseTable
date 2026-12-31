package com.jaysay.coursetable.data.model

import androidx.compose.runtime.Immutable

enum class ImportItemStatus {
    NEW,
    MERGE,
    DUPLICATE,
    CONFLICT
}

enum class ConflictSource {
    EXISTING,
    IMPORTED
}

@Immutable
data class CourseConflict(
    val otherCourseName: String,
    val source: ConflictSource,
    val overlappingWeeks: List<Int>,
    val startPeriod: Int,
    val endPeriod: Int
)

@Immutable
data class ImportPreviewItem(
    val index: Int,
    val course: Course,
    val status: ImportItemStatus,
    val conflicts: List<CourseConflict> = emptyList(),
    val conflictCount: Int = conflicts.size
) {
    val selectedByDefault: Boolean
        get() = status == ImportItemStatus.NEW || status == ImportItemStatus.MERGE
}

@Immutable
data class ImportPreview(val items: List<ImportPreviewItem>) {
    fun count(status: ImportItemStatus): Int = items.count { it.status == status }
}

/**
 * 在写入前分析重复、可合并项与时间冲突。
 *
 * 索引以“星期 + 节次”为键，再精确检查周次交集，避免大课表做全量两两比较。
 */
object CourseImportAnalyzer {
    fun analyze(existing: List<Course>, imported: List<Course>): ImportPreview =
        analyze(existing, imported) {}

    fun analyze(existing: List<Course>, imported: List<Course>, checkActive: () -> Unit): ImportPreview {
        val normalized = imported.map { course ->
            course.copy(weeks = course.weeks.filter { it > 0 }.distinct().sorted())
        }
        val knownWeeksByIdentity = existing.groupBy(Course::importIdentityKey)
            .mapValuesTo(mutableMapOf()) { (_, courses) ->
                courses.flatMap(Course::weeks).filter { it > 0 }.toMutableSet()
            }
        val preliminary = ArrayList<ImportItemStatus>(normalized.size)
        val effective = ArrayList<Course?>(normalized.size)

        normalized.forEach { incoming ->
            val knownWeeks = knownWeeksByIdentity[incoming.importIdentityKey]
            val newWeeks = incoming.weeks.filterNot { week -> knownWeeks?.contains(week) == true }
            val status = when {
                newWeeks.isEmpty() -> ImportItemStatus.DUPLICATE
                knownWeeks != null -> ImportItemStatus.MERGE
                else -> ImportItemStatus.NEW
            }
            preliminary += status
            effective += incoming.takeIf { newWeeks.isNotEmpty() }?.copy(weeks = newWeeks)
            knownWeeksByIdentity.getOrPut(incoming.importIdentityKey) { mutableSetOf() }
                .addAll(incoming.weeks)
        }

        val conflictBuckets = List(normalized.size) { ConflictBucket() }
        val existingBySlot = buildSlotIndex(existing)
        val oldMasks = IntArray(existing.size) { mask(existing[it]) }
        val newMasks = IntArray(effective.size) { effective[it]?.let(::mask) ?: 0 }
        val prior = mutableMapOf<Int, MutableList<Int>>()

        // A pair is encountered exactly once, at its first common period.
        // Preserve existing-before-imported ordering in the eight visible details.
        effective.forEachIndexed { index, candidate ->
            checkActive()
            if (candidate == null) return@forEachIndexed
            for (period in candidate.periods()) {
                val key = slotKey(candidate.dayOfWeek, period)
                for (i in existingBySlot[key].orEmpty()) {
                    val other = existing[i]
                    if (matches(candidate, other, period, newMasks[index], oldMasks[i])) {
                        conflictBuckets[index].record(candidate, other, ConflictSource.EXISTING)
                    }
                }
            }
        }
        effective.forEachIndexed { index, candidate ->
            checkActive()
            if (candidate == null) return@forEachIndexed
            for (period in candidate.periods()) {
                val indexes = prior.getOrPut(slotKey(candidate.dayOfWeek, period)) { mutableListOf() }
                for (i in indexes) {
                    val other = effective[i] ?: continue
                    if (matches(candidate, other, period, newMasks[index], newMasks[i])) {
                        conflictBuckets[index].record(candidate, other, ConflictSource.IMPORTED)
                        conflictBuckets[i].record(other, candidate, ConflictSource.IMPORTED)
                    }
                }
                indexes.add(index)
            }
        }

        return ImportPreview(normalized.mapIndexed { index, course ->
            val bucket = conflictBuckets[index]
            ImportPreviewItem(
                index = index,
                course = course,
                status = if (bucket.count > 0) ImportItemStatus.CONFLICT else preliminary[index],
                conflicts = bucket.details,
                conflictCount = bucket.count
            )
        })
    }

    /**
     * 手工新增/编辑时的单候选冲突检查：直接线性扫描，避免为单个候选
     * 重建整个星期/节次槽位索引（O(课程数) 而不是 O(课程数 × 节次数)）。
     */
    fun findConflicts(
        existing: List<Course>,
        candidate: Course,
        excludedUniqueKeys: Set<String> = emptySet(),
        includeIdentical: Boolean = false
    ): List<CourseConflict> {
        val result = mutableListOf<CourseConflict>()
        existing.forEach { other ->
            if (!includeIdentical && other.importIdentityKey == candidate.importIdentityKey) return@forEach
            if (other.uniqueKey in excludedUniqueKeys) return@forEach
            buildConflict(candidate, other, ConflictSource.EXISTING)?.let(result::add)
        }
        return result
    }

    /**
     * 分析当前课表内部所有课程两两冲突（数据诊断用）。
     * 使用星期/节次槽位索引，仅对同槽课程做周次交集检查，避免全表平方级比较。
     */
    fun findConflictsAmong(courses: List<Course>): List<CourseConflict> {
        val result = mutableListOf<CourseConflict>()
        visitConflicts(courses, {}) { a, b -> result += requireNotNull(buildConflict(a, b, ConflictSource.EXISTING)) }
        return result
    }

    fun countConflicts(courses: List<Course>, checkActive: () -> Unit = {}): Int {
        var count = 0
        visitConflicts(courses, checkActive) { _, _ -> count++ }
        return count
    }

    private inline fun visitConflicts(courses: List<Course>, checkActive: () -> Unit, visit: (Course, Course) -> Unit) {
        val masks = IntArray(courses.size) { mask(courses[it]) }
        buildSlotIndex(courses).forEach { (key, indexes) ->
            for (i in indexes.indices) {
                checkActive()
                val first = indexes[i]
                for (j in i + 1 until indexes.size) {
                    val second = indexes[j]
                    val a = courses[first]
                    val b = courses[second]
                    if (matches(a, b, key % 100, masks[first], masks[second])) visit(a, b)
                }
            }
        }
    }

    private fun mask(course: Course): Int {
        var result = 0
        for (week in course.weeks) {
            if (week !in 1..30) return -1
            result = result or (1 shl (week - 1))
        }
        return result
    }

    private fun matches(a: Course, b: Course, period: Int, aMask: Int, bMask: Int): Boolean {
        if (period != maxOf(a.startPeriod, b.startPeriod) || a.importIdentityKey == b.importIdentityKey) return false
        if (aMask == -1 || bMask == -1) return a.weeks.any { it in b.weeks }
        return aMask and bMask != 0
    }

    private fun buildSlotIndex(courses: List<Course>): Map<Int, List<Int>> {
        val index = mutableMapOf<Int, MutableList<Int>>()
        courses.forEachIndexed { courseIndex, course ->
            course.periods().forEach { period ->
                index.getOrPut(slotKey(course.dayOfWeek, period)) { mutableListOf() }
                    .add(courseIndex)
            }
        }
        return index
    }

    private fun buildConflict(
        candidate: Course,
        other: Course,
        source: ConflictSource
    ): CourseConflict? {
        if (candidate.dayOfWeek != other.dayOfWeek) return null
        val start = maxOf(candidate.startPeriod, other.startPeriod)
        val end = minOf(candidate.endPeriod, other.endPeriod)
        if (start > end) return null
        val overlapWeeks = candidate.weeks.toSet().intersect(other.weeks.toSet()).sorted()
        if (overlapWeeks.isEmpty()) return null
        return CourseConflict(
            otherCourseName = other.courseName.ifBlank { "未命名课程" },
            source = source,
            overlappingWeeks = overlapWeeks,
            startPeriod = start,
            endPeriod = end
        )
    }

    private fun Course.periods(): IntRange = startPeriod..endPeriod

    private fun slotKey(dayOfWeek: Int, period: Int): Int = dayOfWeek * 100 + period

    private class ConflictBucket {
        var count = 0
        val details = mutableListOf<CourseConflict>()

        fun record(candidate: Course, other: Course, source: ConflictSource) {
            if (++count <= MAX_CONFLICT_DETAILS) details += requireNotNull(buildConflict(candidate, other, source))
        }
    }

    private const val MAX_CONFLICT_DETAILS = 8
}
