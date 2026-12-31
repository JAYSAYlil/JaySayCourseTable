package com.jaysay.coursetable

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jaysay.coursetable.data.backup.BackupData
import com.jaysay.coursetable.data.history.CourseSnapshotDiff
import com.jaysay.coursetable.data.history.CourseSnapshotSummary
import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.model.CourseMerger
import com.jaysay.coursetable.data.model.ImportMergeResult
import com.jaysay.coursetable.data.model.ScheduleViewMode
import com.jaysay.coursetable.data.parser.ExcelParser
import com.jaysay.coursetable.data.preferences.AppPreferences
import com.jaysay.coursetable.data.preferences.PreferencesManager
import com.jaysay.coursetable.data.preferences.ViewModeWriteGate
import com.jaysay.coursetable.data.repository.CourseRepository
import com.jaysay.coursetable.data.repository.TableData
import com.jaysay.coursetable.data.storage.DataCorruptionException
import com.jaysay.coursetable.data.storage.WriteProtectionGate
import com.jaysay.coursetable.data.transfer.ImportDraftStore
import com.jaysay.coursetable.data.transfer.ImportDraftWriteGate
import com.jaysay.coursetable.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Immutable
data class MainUiState(
    val tables: List<TableData> = listOf(TableData.placeholder()),
    val preferences: AppPreferences = AppPreferences(),
    val activeTableIndex: Int = 0,
    val currentWeek: Int = 1,
    val isLoading: Boolean = true,
    /** 非空时必须持续展示，且所有普通持久化入口处于只读保护。 */
    val persistentDataError: String? = null,
    /** Optimistic presentation only; tables always contains the last confirmed data. */
    val pendingViewModes: Map<Int, ScheduleViewMode> = emptyMap(),
    // 会话内身份，重命名、移动下标时保持不变。恢复整份数据时重新分配，不写入 JSON。
    internal val tableKeys: List<Any> = List(tables.size) { Any() }
) {
    val activeTable: TableData get() {
        val table = tables.getOrElse(activeTableIndex) { TableData.placeholder() }
        return pendingViewModes[activeTableIndex]?.let { table.copy(viewMode = it) } ?: table
    }
    val courses: List<Course> get() = activeTable.courses
    val isReadOnly: Boolean get() = persistentDataError != null
}

internal class LastLiveTableException : IllegalStateException()

private fun Map<Int, ScheduleViewMode>.afterRemoving(index: Int) =
    minus(index).mapKeys { (i, _) -> if (i > index) i - 1 else i }

internal fun MainUiState.afterDeleting(index: Int): MainUiState {
    require(index in tables.indices)
    val survivor = if (index != activeTableIndex) activeTableIndex else {
        (index - 1 downTo 0).firstOrNull { !tables[it].archived }
            ?: (index + 1..tables.lastIndex).firstOrNull { !tables[it].archived }
            ?: throw LastLiveTableException()
    }
    val active = if (survivor > index) survivor - 1 else survivor
    val table = tables[survivor]
    return copy(
        tables = tables.filterIndexed { i, _ -> i != index },
        tableKeys = tableKeys.filterIndexed { i, _ -> i != index },
        activeTableIndex = active,
        preferences = preferences.copy(activeTableIndex = active),
        currentWeek = if (index == activeTableIndex) TimeUtils.todayWeek(table.semesterStart, table.totalWeeks) else currentWeek,
        pendingViewModes = pendingViewModes.afterRemoving(index)
    )
}

/**
 * 统一管理课表状态和串行化磁盘写入，避免界面重建丢状态或连续操作互相覆盖。
 */
class MainViewModel @JvmOverloads constructor(
    application: Application,
    private val tableWriter: (suspend (List<TableData>) -> Unit)? = null
) : AndroidViewModel(application) {
    private val repository = CourseRepository(application)
    private val preferencesManager = PreferencesManager(application)
    private val writeMutex = Mutex()
    private val viewModeWrites = ViewModeWriteGate()
    private val writeProtection = WriteProtectionGate()
    private val importDraftStore = ImportDraftStore(application)
    private val importDraftWriteGate = ImportDraftWriteGate()

    var state by mutableStateOf(MainUiState())
        private set

    // The picker grant lives only for this flow. Do not persist the URI to course files.
    internal var pendingSheets by mutableStateOf<Pair<android.net.Uri, List<String>>?>(null)

    /** Keep the preview across rotations. ImportDraftStore restores it after process death. */
    var stagedCourseImport by mutableStateOf<ExcelParser.ParseResult?>(null)
        private set

    var historySnapshots by mutableStateOf<List<CourseSnapshotSummary>>(emptyList())
        private set

    init {
        viewModelScope.launch {
            val tablesResult = runCatching { repository.loadPair() }
            tablesResult.onSuccess { (tables, preferences) ->
                val requested = preferences.activeTableIndex.coerceIn(tables.indices)
                val active = requested.takeIf { !tables[it].archived }
                    ?: tables.indexOfFirst { !it.archived }.takeIf { it >= 0 }
                    ?: requested
                state = MainUiState(
                    tables = tables,
                    preferences = preferences.copy(activeTableIndex = active),
                    activeTableIndex = active,
                    currentWeek = TimeUtils.todayWeek(tables[active].semesterStart, tables[active].totalWeeks),
                    isLoading = false
                )
                stagedCourseImport = runCatching { importDraftStore.load() }.getOrNull()
            }.onFailure { error ->
                val message = when (error) {
                    is DataCorruptionException -> error.message ?: "课表数据及其备份均无法读取"
                    else -> "课表数据读取失败：${error.message ?: "未知错误"}"
                }
                writeProtection.lock(message)
                state = MainUiState(isLoading = false, persistentDataError = message)
            }
        }
    }

    fun setWeek(week: Int) {
        state = state.copy(currentWeek = week.coerceIn(1, state.activeTable.totalWeeks))
    }

    fun stageCourseImport(result: ExcelParser.ParseResult) {
        val revision = importDraftWriteGate.nextRevision()
        stagedCourseImport = result
        // 草稿写盘失败意味着进程被杀后导入内容无法恢复，至少要留下可排查的日志。
        viewModelScope.launch(Dispatchers.IO) {
            importDraftWriteGate.runIfCurrent(revision) {
                runCatching { importDraftStore.save(result) }
                    .onFailure { android.util.Log.w(TAG, "导入草稿暂存失败", it) }
            }
        }
    }

    fun clearStagedCourseImport() {
        val revision = importDraftWriteGate.nextRevision()
        stagedCourseImport = null
        viewModelScope.launch(Dispatchers.IO) {
            importDraftWriteGate.runIfCurrent(revision) {
                runCatching { importDraftStore.clear() }
                    .onFailure { android.util.Log.w(TAG, "导入草稿清理失败；已取消的导入可能在下次启动时重新弹出", it) }
            }
        }
    }

    fun locateToday() {
        val table = state.activeTable
        state = state.copy(currentWeek = TimeUtils.todayWeek(table.semesterStart, table.totalWeeks))
    }

    fun updatePreferences(preferences: AppPreferences, onError: (Throwable) -> Unit = {}) =
        launchWrite(onError, allowWhenReadOnly = true) {
        // 设置页在只读保护时只开放外观类入口，使用独立偏好文件保存。
        val safe = preferences.copy(activeTableIndex = state.activeTableIndex)
        preferencesManager.save(safe)
        state = state.copy(preferences = safe)
    }

    fun updateActiveTable(table: TableData, onError: (Throwable) -> Unit = {}) {
        launchTableWrite(state.activeTableIndex, onError) { targetIndex ->
            // 设置页只负责学期和节次配置；保留可能在排队写入期间变化的课程、名称和视图状态。
            val updated = mutateTable(targetIndex) { current ->
                table.copy(
                    name = current.name,
                    courses = current.courses,
                    viewMode = current.viewMode,
                    archived = current.archived,
                    archivedAt = current.archivedAt
                )
            } ?: return@launchTableWrite
            state = if (state.activeTableIndex == targetIndex) {
                val safeTable = updated[targetIndex]
                state.copy(tables = updated, currentWeek = state.currentWeek.coerceIn(1, safeTable.totalWeeks))
            } else {
                state.copy(tables = updated)
            }
        }
    }

    /**
     * 视图模式是纯展示偏好：界面状态立即切换，不等待整表持久化；
     * 写入仍在串行互斥区完成。写入失败时回滚展示状态（仅当用户此后未再次切换），
     * 交由 onError 提示。视图模式的变更不会产生课程历史快照（见 CourseRepository）。
     */
    fun setScheduleViewMode(mode: ScheduleViewMode, onError: (Throwable) -> Unit = {}) {
        val targetIndex = state.activeTableIndex
        if (state.tables.getOrNull(targetIndex) == null || state.activeTable.viewMode == mode) return
        val key = state.tableKeys[targetIndex]
        val request = viewModeWrites.begin(key)
        state = state.copy(pendingViewModes = state.pendingViewModes + (targetIndex to mode))
        launchWrite({ error ->
            if (viewModeWrites.finish(key, request)) {
                // Removing the preview reveals the last successful save, not an earlier failed preview.
                state = state.copy(pendingViewModes = state.pendingViewModes - state.tableKeys.indexOf(key))
                onError(error)
            }
        }) {
            if (!viewModeWrites.isCurrent(key, request)) return@launchWrite
            val index = state.tableKeys.indexOf(key)
            val updated = mutateTable(index) { it.copy(viewMode = mode) } ?: return@launchWrite
            val nextPending = if (viewModeWrites.finish(key, request)) {
                state.pendingViewModes - index
            } else state.pendingViewModes
            state = state.copy(tables = updated, pendingViewModes = nextPending)
        }
    }

    fun updateCourses(
        transform: (List<Course>) -> List<Course>,
        onComplete: () -> Unit = {},
        onError: (Throwable) -> Unit = {}
    ) {
        launchTableWrite(state.activeTableIndex, onError) { targetIndex ->
            val updated = mutateTable(targetIndex) { it.copy(courses = transform(it.courses)) }
                ?: return@launchTableWrite
            state = state.copy(tables = updated)
            onComplete()
        }
    }

    fun importCourses(
        imported: List<Course>,
        onComplete: (ImportMergeResult) -> Unit,
        onError: (Throwable) -> Unit = {}
    ) {
        launchTableWrite(state.activeTableIndex, onError) { targetIndex ->
            val courses = state.tables.getOrNull(targetIndex)?.courses ?: return@launchTableWrite
            val result = kotlinx.coroutines.withContext(Dispatchers.Default) {
                CourseMerger.mergeImported(courses, imported)
            }
            val updated = mutateTable(targetIndex) { it.copy(courses = result.courses) }
                ?: return@launchTableWrite
            state = state.copy(tables = updated)
            onComplete(result)
        }
    }

    fun selectTable(index: Int, onError: (Throwable) -> Unit = {}) = launchTableWrite(index, onError) { index ->
        if (index !in state.tables.indices || state.tables[index].archived) return@launchTableWrite
        val preferences = state.preferences.copy(activeTableIndex = index)
        preferencesManager.save(preferences)
        val table = state.tables[index]
        state = state.copy(
            preferences = preferences,
            activeTableIndex = index,
            currentWeek = TimeUtils.todayWeek(table.semesterStart, table.totalWeeks)
        )
    }

    fun deleteTable(index: Int, onError: (Throwable) -> Unit = {}) = launchTableWrite(index, onError) { index ->
        val next = state.afterDeleting(index)
        val committed = repository.saveTogether(next.tables, next.preferences)
        viewModeWrites.discard(state.tableKeys[index])
        // 写盘期间仍可切换视图和周次。只淘汰被删课表的请求，其他预览随课表移动。
        state = next.copy(
            tables = committed,
            pendingViewModes = state.pendingViewModes.afterRemoving(index),
            currentWeek = if (index == state.activeTableIndex) next.currentWeek else state.currentWeek
        )
    }

    fun addTable(onError: (Throwable) -> Unit = {}) = launchWrite(onError) {
        val tables = state.tables + TableData(
            name = "课表${state.tables.size + 1}",
            courses = emptyList(),
            semesterStart = TimeUtils.currentWeekStartDate()
        )
        repository.saveAllTables(tables)
        state = state.copy(tables = tables, tableKeys = state.tableKeys + Any())
    }

    fun renameTable(index: Int, name: String, onError: (Throwable) -> Unit = {}) = launchTableWrite(index, onError) { index ->
        if (index !in state.tables.indices) return@launchTableWrite
        val tables = state.tables.toMutableList()
        tables[index] = tables[index].copy(name = name.trim().ifEmpty { "课表${index + 1}" })
        repository.saveAllTables(tables)
        state = state.copy(tables = tables)
    }

    fun duplicateTable(index: Int, onError: (Throwable) -> Unit = {}) = launchTableWrite(index, onError) { index ->
        val source = state.tables.getOrNull(index) ?: return@launchTableWrite
        val copy = source.copy(
            name = "${source.name} 副本",
            archived = false,
            archivedAt = null
        )
        val tables = state.tables + copy
        repository.saveAllTables(tables)
        state = state.copy(tables = tables, tableKeys = state.tableKeys + Any())
    }

    fun setTableArchived(index: Int, archived: Boolean, onError: (Throwable) -> Unit = {}) = launchTableWrite(index, onError) { index ->
        val target = state.tables.getOrNull(index) ?: return@launchTableWrite
        if (target.archived == archived) return@launchTableWrite
        if (archived && state.tables.count { !it.archived } <= 1) {
            throw LastLiveTableException()
        }
        val tables = state.tables.toMutableList()
        tables[index] = target.copy(
            archived = archived,
            archivedAt = if (archived) Instant.now().toString() else null
        )
        var active = state.activeTableIndex
        if (archived && active == index) active = tables.indexOfFirst { !it.archived }
        val preferences = state.preferences.copy(activeTableIndex = active)
        val committed = repository.saveTogether(tables, preferences)
        val week = if (active == state.activeTableIndex) state.currentWeek
            else TimeUtils.todayWeek(tables[active].semesterStart, tables[active].totalWeeks)
        state = state.copy(tables = committed, preferences = preferences, activeTableIndex = active, currentWeek = week)
    }

    fun refreshHistory(onError: (Throwable) -> Unit = {}) = viewModelScope.launch {
        runCatching { repository.listSnapshots() }
            .onSuccess { historySnapshots = it }
            .onFailure(onError)
    }

    fun previewHistory(id: String, onResult: (CourseSnapshotDiff) -> Unit, onError: (Throwable) -> Unit = {}) =
        viewModelScope.launch {
            runCatching { repository.previewSnapshot(id) }.onSuccess(onResult).onFailure(onError)
        }

    fun restoreHistory(id: String, onComplete: () -> Unit = {}, onError: (Throwable) -> Unit = {}) =
        launchWrite(onError, allowWhenReadOnly = true) {
            val tables = repository.snapshotTables(id)
            val active = state.activeTableIndex.coerceIn(tables.indices).takeIf { !tables[it].archived }
                ?: tables.indexOfFirst { !it.archived }.takeIf { it >= 0 } ?: 0
            val preferences = state.preferences.copy(activeTableIndex = active)
            repository.saveTogether(tables, preferences, restoring = true)
            writeProtection.unlockAfterValidatedRestore()
            viewModeWrites.invalidateAll()
            state = state.copy(
                tables = tables,
                tableKeys = List(tables.size) { Any() },
                pendingViewModes = emptyMap(),
                preferences = preferences,
                activeTableIndex = active,
                currentWeek = TimeUtils.todayWeek(tables[active].semesterStart, tables[active].totalWeeks),
                persistentDataError = null
            )
            historySnapshots = repository.listSnapshots()
            onComplete()
        }

    fun backupSnapshot(): BackupData = BackupData(state.tables, state.preferences)

    fun restoreBackup(
        backup: BackupData,
        onComplete: () -> Unit,
        onError: (Throwable) -> Unit = {}
    ) = launchWrite(onError, allowWhenReadOnly = true) {
        val active = backup.preferences.activeTableIndex.coerceIn(backup.tables.indices)
            .takeUnless { backup.tables[it].archived } ?: backup.tables.indexOfFirst { !it.archived }
        val preferences = backup.preferences.copy(activeTableIndex = active)
        repository.saveTogether(backup.tables, preferences, restoring = true)
        val table = backup.tables[active]
        writeProtection.unlockAfterValidatedRestore()
        viewModeWrites.invalidateAll()
        state = state.copy(
            tables = backup.tables,
            tableKeys = List(backup.tables.size) { Any() },
            pendingViewModes = emptyMap(),
            preferences = preferences,
            activeTableIndex = active,
            currentWeek = TimeUtils.todayWeek(table.semesterStart, table.totalWeeks),
            persistentDataError = null
        )
        onComplete()
    }

    /**
     * 修改并持久化指定课表的共用入口：变换 → 保存 → 返回更新后的列表。
     * 调用方必须在 launchWrite 的互斥区内调用。
     */
    private suspend fun mutateTable(index: Int, transform: (TableData) -> TableData): List<TableData>? {
        val updated = state.tables.toMutableList()
        if (index !in updated.indices) return null
        updated[index] = transform(updated[index])
        if (tableWriter != null) tableWriter.invoke(updated) else repository.saveAllTables(updated)
        return updated
    }

    // 排队期间可能已删除前一行或恢复备份。锁内重新定位，绝不能把操作套在同下标的新课表上。
    private fun launchTableWrite(index: Int, onError: (Throwable) -> Unit, block: suspend (Int) -> Unit): kotlinx.coroutines.Job {
        val key = state.tableKeys.getOrNull(index)
        return launchWrite(onError) {
            val current = state.tableKeys.indexOf(key)
            if (current >= 0) block(current)
        }
    }

    private fun launchWrite(
        onError: (Throwable) -> Unit,
        allowWhenReadOnly: Boolean = false,
        block: suspend () -> Unit
    ) = viewModelScope.launch {
        runCatching {
            writeMutex.withLock {
                if (!allowWhenReadOnly) writeProtection.requireWritable()
                block()
            }
        }.onFailure(onError)
    }

    private companion object {
        const val TAG = "MainViewModel"
    }
}
