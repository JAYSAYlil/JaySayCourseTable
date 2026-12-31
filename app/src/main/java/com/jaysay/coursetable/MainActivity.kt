package com.jaysay.coursetable
import com.jaysay.coursetable.ui.components.AppIconButton as IconButton

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.jaysay.coursetable.ui.components.HeroOverlay
import com.jaysay.coursetable.ui.components.HeroRegistry
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import com.jaysay.coursetable.util.TimeUtils
import androidx.compose.foundation.ScrollState
import androidx.compose.animation.AnimatedVisibility
import com.jaysay.coursetable.ui.screen.LocalCurrentMinuteState
import com.jaysay.coursetable.ui.screen.NextWeekPane
import com.jaysay.coursetable.ui.screen.rememberCurrentMinute
import com.jaysay.coursetable.util.LocalTodayState
import com.jaysay.coursetable.util.rememberToday
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.jaysay.coursetable.data.backup.AutoBackup
import com.jaysay.coursetable.data.backup.BackupData
import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.model.CourseImportAnalyzer
import com.jaysay.coursetable.data.model.ImportPreview
import kotlinx.coroutines.ensureActive
import com.jaysay.coursetable.data.model.CourseSeriesOperations
import com.jaysay.coursetable.data.model.CourseSeriesUndo
import com.jaysay.coursetable.data.parser.ExcelParser
import com.jaysay.coursetable.data.parser.AiScheduleResult
import com.jaysay.coursetable.data.preferences.CustomBackgroundStore
import com.jaysay.coursetable.data.reminder.AutostartHelper
import com.jaysay.coursetable.data.reminder.ReminderPermissions
import com.jaysay.coursetable.data.reminder.ReminderScheduler
import com.jaysay.coursetable.data.reminder.ReminderSuppression
import com.jaysay.coursetable.data.transfer.ImportExportCoordinator
import com.jaysay.coursetable.ui.screen.CourseDetailScreen
import com.jaysay.coursetable.ui.screen.CourseEditDialog
import com.jaysay.coursetable.ui.screen.CourseEditScope
import com.jaysay.coursetable.ui.screen.MoveScopeDialog
import com.jaysay.coursetable.ui.screen.CourseTableScreen
import com.jaysay.coursetable.ui.screen.AgendaScreen
import com.jaysay.coursetable.ui.screen.AiExcelConvertScreen
import com.jaysay.coursetable.ui.screen.CalendarExceptionScreen
import com.jaysay.coursetable.ui.screen.HistoryScreen
import com.jaysay.coursetable.ui.screen.ImportConfirmScreen
import com.jaysay.coursetable.ui.screen.SettingsScreen
import com.jaysay.coursetable.ui.screen.TableManageScreen
import com.jaysay.coursetable.ui.theme.*
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import com.jaysay.coursetable.widget.CourseWidgetProvider
import com.jaysay.coursetable.ui.components.AppTopBar
import com.jaysay.coursetable.ui.components.BackupRestoreConfirmDialog
import com.jaysay.coursetable.ui.components.ConflictConfirmDialog
import com.jaysay.coursetable.ui.components.DetailDeleteConfirmDialog
import com.jaysay.coursetable.ui.components.EncryptedExportPasswordDialog
import com.jaysay.coursetable.ui.components.EncryptedImportPasswordDialog
import com.jaysay.coursetable.ui.components.PasteImportDialog
import com.jaysay.coursetable.ui.components.PendingConflictChange
import com.jaysay.coursetable.ui.components.CustomBackgroundImage
import com.jaysay.coursetable.ui.components.rememberCustomBackground
import com.jaysay.coursetable.data.repository.TableData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private lateinit var model: MainViewModel
    private val pendingBackupRestore = mutableStateOf<BackupData?>(null)
    private val pendingEncryptedBackupImport = mutableStateOf<Uri?>(null)
    private var pendingEncryptedExportPassword: CharArray? = null
    private val requestedCourseSeries = mutableStateOf<String?>(null)
    private val requestedTableIndex = mutableIntStateOf(-1)
    private val requestedShortcutAction = mutableStateOf<String?>(null)
    /** 从系统设置/权限弹窗返回后递增，触发提醒状态重新检查。 */
    private val reminderStatusTick = mutableIntStateOf(0)
    private lateinit var fileTransfer: ImportExportCoordinator

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> uri?.let { fileTransfer.handleFileImport(it) } }

    private val fullBackupExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? -> uri?.let { fileTransfer.handleBackupExport(it, sanitized = false) } }

    private val sanitizedBackupExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? -> uri?.let { fileTransfer.handleBackupExport(it, sanitized = true) } }

    private val encryptedBackupExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val password = pendingEncryptedExportPassword
        pendingEncryptedExportPassword = null
        if (uri != null && password != null) fileTransfer.handleBackupExport(uri, sanitized = false, password = password)
        else password?.fill('\u0000')
    }

    private val backupImportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> uri?.let { fileTransfer.handleBackupImport(it) } }

    private val icsExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri: Uri? -> uri?.let { fileTransfer.handleIcsExport(it) } }

    private val diagnosticsExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? -> uri?.let(fileTransfer::handleDiagnosticsExport) }

    private val excelTemplateExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri: Uri? -> uri?.let(fileTransfer::handleExcelTemplateExport) }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { reminderStatusTick.intValue++ }

    private val autoBackupLocationLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        // CreateDocument 授予的写权限默认只在本次进程内有效；
        // 申请持久化后重启应用仍可向同一位置自动覆盖备份。
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }.onFailure {
            showSaveError(it)
            return@registerForActivityResult
        }
        model.updatePreferences(
            model.state.preferences.copy(autoBackupUri = uri.toString(), autoBackupEnabled = true),
            ::showSaveError
        )
    }

    private val backgroundImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            runCatching { CustomBackgroundStore.import(this@MainActivity, uri) }
                .onSuccess { storedRevision ->
                    val current = model.state.preferences.customBackgroundRevision
                    model.updatePreferences(
                        model.state.preferences.copy(
                            customBackgroundRevision = maxOf(storedRevision, current + 1L)
                        ),
                        ::showSaveError
                    )
                    Toast.makeText(this@MainActivity, getString(R.string.main_toast_custom_background_applied), Toast.LENGTH_SHORT).show()
                }
                .onFailure { showError(getString(R.string.main_toast_background_set_failed), it) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // targetSdk 35 起系统强制 edge-to-edge；显式启用后系统栏始终透明，
        // 具体栏位背景由 JaySayTheme 的 decorView 底色与 Compose 图层控制。
        enableEdgeToEdge()
        model = ViewModelProvider(this)[MainViewModel::class.java]
        captureCourseRequest(intent)
        // 动态快捷方式安装涉及 Binder IPC，迁至后台线程并保证每进程只执行一次，加速冷启动首帧。
        val appContext = applicationContext
        lifecycleScope.launch(Dispatchers.Default) {
            AppShortcuts.installOnce(appContext)
        }
        fileTransfer = ImportExportCoordinator(
            activity = this,
            model = model,
            onPendingImport = model::stageCourseImport,
            onPendingBackupRestore = { pendingBackupRestore.value = it },
            onEncryptedBackupPasswordRequired = { pendingEncryptedBackupImport.value = it },
            showError = ::showError,
            showToast = { message -> Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
        )

        setContent { AppContent() }
    }

    @Composable
    internal fun AppContent() {
        Box(Modifier.fillMaxSize()) {
            model.pendingSheets?.let { (uri, sheets) ->
                com.jaysay.coursetable.ui.components.AppAlertDialog(
                    onDismissRequest = { model.pendingSheets = null },
                    title = { Text(stringResource(R.string.import_choose_sheet)) },
                    text = {
                        LazyColumn(Modifier.heightIn(max = 360.dp)) {
                            items(sheets) { sheet ->
                                TextButton(
                                    onClick = {
                                        model.pendingSheets = null
                                        fileTransfer.handleFileImport(uri, sheet)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(sheet) }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { model.pendingSheets = null }) { Text(stringResource(R.string.import_cancel)) }
                    }
                )
            }
            val todayState = rememberToday()
            val currentMinuteState = rememberCurrentMinute()
            val today = todayState.value
            // 屏幕位置持久化，Activity 重建（旋转/进程回收）后不会跳回主界面。
            var currentScreenOrdinal by rememberSaveable { mutableIntStateOf(Screen.MAIN.ordinal) }
            var aiImportOrigin by rememberSaveable { mutableStateOf(false) }
            var aiConversionResult by remember { mutableStateOf<AiScheduleResult?>(null) }
            fun currentScreen(): Screen = Screen.entries.getOrNull(currentScreenOrdinal) ?: Screen.MAIN
            // 详情页使用跨编辑稳定的 seriesKey 保存恢复依据，并记录从主课表还是日程列表进入。
            var selectedCourseSeriesKey by rememberSaveable { mutableStateOf<String?>(null) }
            // 同一系列会因“仅当前周”编辑拆成多条记录，所以还要记住点中的是哪一条；
            // 否则详情页永远显示系列里的第一条，表现为“其他周都显示成第 N 周那条”。
            var selectedCourseOccurrenceKey by rememberSaveable { mutableStateOf<String?>(null) }
            // 日程列表的某一项代表某个具体周次。保留它，避免编辑时错误采用应用当前周。
            var selectedCourseOccurrenceWeek by rememberSaveable { mutableIntStateOf(0) }
            var detailOriginOrdinal by rememberSaveable { mutableIntStateOf(Screen.MAIN.ordinal) }
            var calendarOriginOrdinal by rememberSaveable { mutableIntStateOf(Screen.SETTINGS.ordinal) }
            var selectedCourse by remember { mutableStateOf<Course?>(null) }
            var showAddDialog by rememberSaveable { mutableStateOf(false) }
            var showEditDialog by rememberSaveable { mutableStateOf(false) }
            // 编辑目标按 seriesKey + 具体记录持久化；课程本体从当前课表恢复，旋转后弹窗不再出现“开关在、内容丢”。
            var editingSeriesKey by rememberSaveable { mutableStateOf<String?>(null) }
            var editingOccurrenceKey by rememberSaveable { mutableStateOf<String?>(null) }
            // 本次编辑作用在“哪一周的那次课”上；从日程列表进入时可能不是当前周。
            var editingAnchorWeek by rememberSaveable { mutableIntStateOf(0) }
            // 新增弹窗的星期/节次预设；0 表示未预设（day 有效范围 1-7，period 1-30）
            var addCoursePresetDay by rememberSaveable { mutableIntStateOf(0) }
            var addCoursePresetPeriod by rememberSaveable { mutableIntStateOf(0) }
            // 详情删除确认同理只持久化 seriesKey，课程对象在数据就绪后按系列还原。
            var pendingDeleteSeriesKey by rememberSaveable { mutableStateOf<String?>(null) }
            val state = model.state
            val activeTableSnapshot = state.activeTable
            // 排除 viewMode：切视图不应重置弹窗/编辑上下文，也不触发多余的依赖变化。
            val changeContext = remember(
                state.activeTableIndex, activeTableSnapshot.courses, activeTableSnapshot.periods,
                activeTableSnapshot.semesterStart, activeTableSnapshot.totalWeeks,
                activeTableSnapshot.excludedWeeks, activeTableSnapshot.dateExceptions,
                state.currentWeek, state.isReadOnly
            ) { Any() }
            var pendingConflictChange by remember(changeContext) { mutableStateOf<PendingConflictChange?>(null) }
            var pendingMove by remember(changeContext) { mutableStateOf<Pair<Course, Int>?>(null) }
            var showPasteImportDialog by rememberSaveable { mutableStateOf(false) }
            var showEncryptedExportDialog by rememberSaveable { mutableStateOf(false) }
            var scheduleFocusedDay by rememberSaveable { mutableIntStateOf(today.dayOfWeek.value) }
            var makeupId by rememberSaveable { mutableStateOf<String?>(null) }
            var makeupDay by rememberSaveable { mutableIntStateOf(0) }
            val editing = showEditDialog || showAddDialog || pendingConflictChange != null || pendingMove != null
            val snackbarHostState = remember { SnackbarHostState() }
            val coroutineScope = rememberCoroutineScope()
            val screenStateHolder = rememberSaveableStateHolder()
            val customBackground = rememberCustomBackground(state.preferences.customBackgroundRevision)
            val customBackgroundActive = customBackground != null

            JaySayTheme(
                themeMode = state.preferences.themeMode,
                themeAccent = state.preferences.themeAccent,
                highContrast = state.preferences.highContrast,
                transparentSystemBars = customBackgroundActive && currentScreen() == Screen.MAIN
            ) {
                if (state.isLoading) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                    return@JaySayTheme
                }

                fun detailOrigin(): Screen = Screen.entries.getOrNull(detailOriginOrdinal)
                    ?.takeIf { it == Screen.MAIN || it == Screen.AGENDA }
                    ?: Screen.MAIN
                fun calendarOrigin(): Screen = Screen.entries.getOrNull(calendarOriginOrdinal)
                    ?.takeIf { it == Screen.MAIN || it == Screen.SETTINGS }
                    ?: Screen.SETTINGS
                val closeCourseDetail: () -> Unit = {
                    makeupId = null
                    selectedCourse = null
                    selectedCourseSeriesKey = null
                    selectedCourseOccurrenceKey = null
                    selectedCourseOccurrenceWeek = 0
                    currentScreenOrdinal = detailOrigin().ordinal
                }
                val openCourseDetail: (Course, Screen, Int?) -> Unit = { course, origin, occurrenceWeek ->
                    selectedCourse = course
                    selectedCourseSeriesKey = course.seriesKey
                    selectedCourseOccurrenceKey = course.uniqueKey
                    selectedCourseOccurrenceWeek = occurrenceWeek ?: state.currentWeek.takeIf { it in course.weeks }
                        ?: course.weeks.firstOrNull() ?: state.currentWeek
                    val date = TimeUtils.semesterDateOrNull(state.activeTable.semesterStart, selectedCourseOccurrenceWeek, course.dayOfWeek)
                    makeupId = if (state.courses.any { it === course }) null else state.activeTable.dateExceptions
                        .firstOrNull { it.date == date?.toString() && it.makeupCourse?.copy(dayOfWeek = course.dayOfWeek) == course }?.id
                    makeupDay = course.dayOfWeek
                    detailOriginOrdinal = origin.ordinal
                    currentScreenOrdinal = Screen.COURSE_DETAIL.ordinal
                }
                val canModify = makeupId == null && state.persistentDataError == null

                // 数据就绪后按“系列 + 具体记录”还原/刷新详情；课程已不存在则回到真实来源页。
                // 一个系列可能有多条记录（“仅当前周”编辑会拆周），必须优先命中当初点中的那一条。
                LaunchedEffect(
                    state.isLoading,
                    state.courses,
                    selectedCourseSeriesKey,
                    selectedCourseOccurrenceKey,
                    selectedCourseOccurrenceWeek,
                    state.activeTable.dateExceptions,
                    currentScreenOrdinal
                ) {
                    if (state.isLoading) return@LaunchedEffect
                    if (currentScreen() != Screen.COURSE_DETAIL) return@LaunchedEffect
                    val seriesKey = selectedCourseSeriesKey
                    if (seriesKey != null) {
                        val resolved = if (makeupId != null) {
                            state.activeTable.dateExceptions.firstOrNull { it.id == makeupId }
                                ?.makeupCourse?.copy(dayOfWeek = makeupDay)
                        } else state.courses.occurrence(seriesKey, selectedCourseOccurrenceKey, selectedCourseOccurrenceWeek)
                        selectedCourse = resolved
                        if (resolved == null) closeCourseDetail() else selectedCourseOccurrenceKey = resolved.uniqueKey
                    } else if (currentScreen() == Screen.COURSE_DETAIL) {
                        closeCourseDetail()
                    }
                }

                val editTarget = if (showEditDialog) {
                    editingSeriesKey?.let { key ->
                        state.courses.occurrence(key, editingOccurrenceKey, editingAnchorWeek)
                    }
                } else null

                // 持久化的编辑目标在数据变化后已不存在（如恢复备份、删除课程）时，自动收起编辑弹窗。
                LaunchedEffect(showEditDialog, editingSeriesKey, state.courses) {
                    if (showEditDialog && editingSeriesKey != null && editTarget == null) {
                        showEditDialog = false
                        editingSeriesKey = null
                    }
                }

                LaunchedEffect(state.isLoading, state.activeTableIndex, requestedCourseSeries.value, editing) {
                    if (editing) return@LaunchedEffect
                    val requestedSeries = requestedCourseSeries.value ?: return@LaunchedEffect
                    if (state.isLoading) return@LaunchedEffect
                    val targetTable = requestedTableIndex.intValue
                    if (targetTable in state.tables.indices && targetTable != state.activeTableIndex) {
                        model.selectTable(targetTable, ::showSaveError)
                    } else {
                        state.courses.firstOrNull { it.seriesKey == requestedSeries }?.let { course ->
                            openCourseDetail(course, Screen.MAIN, null)
                        }
                        requestedCourseSeries.value = null
                        requestedTableIndex.intValue = -1
                    }
                }

                // 课表或提醒相关偏好变化后重新调度上课提醒并刷新桌面小组件（覆盖式，频率低）。
                // 只监听影响闹钟排布的字段，切主题、换背景等纯外观改动不再触发整轮取消重建。
                val appContext = LocalContext.current.applicationContext
                val reminderTable = state.tables.getOrNull(state.activeTableIndex)
                LaunchedEffect(
                    state.isLoading, state.isReadOnly, state.activeTableIndex, state.preferences.reminderEnabled,
                    state.preferences.reminderMinutes, reminderTable?.courses, reminderTable?.periods,
                    reminderTable?.semesterStart, reminderTable?.totalWeeks, reminderTable?.excludedWeeks,
                    reminderTable?.dateExceptions, reminderTable?.archived
                ) {
                    if (!state.isLoading && !state.isReadOnly) {
                        withContext(Dispatchers.IO) {
                            ReminderScheduler.rescheduleAll(appContext, state.tables, state.preferences)
                        }
                    }
                }
                LaunchedEffect(
                    state.isLoading, state.activeTableIndex,
                    reminderTable?.name, reminderTable?.courses, reminderTable?.periods,
                    reminderTable?.semesterStart, reminderTable?.totalWeeks, reminderTable?.excludedWeeks,
                    reminderTable?.dateExceptions, reminderTable?.weekLabels, reminderTable?.archived,
                    state.preferences.themeAccent
                ) {
                    if (!state.isLoading) {
                        withContext(Dispatchers.IO) {
                            if (CourseWidgetProvider.anyWidgetPresent(appContext)) {
                                CourseWidgetProvider.requestUpdate(appContext)
                            }
                        }
                    }
                }

                // 启动自动备份：数据就绪后每个启动只执行一次，静默覆盖写入用户选择的位置。
                var autoBackupRanForLaunch by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(state.isLoading) {
                    val prefs = state.preferences
                    if (state.isLoading || state.isReadOnly || autoBackupRanForLaunch) return@LaunchedEffect
                    if (!prefs.autoBackupEnabled || prefs.autoBackupUri.isBlank()) return@LaunchedEffect
                    autoBackupRanForLaunch = true
                    val uri = runCatching { Uri.parse(prefs.autoBackupUri) }.getOrNull()
                        ?: return@LaunchedEffect
                    AutoBackup.write(this@MainActivity, uri, model.backupSnapshot())
                        .onFailure { error ->
                            Toast.makeText(
                                this@MainActivity,
                                getString(R.string.main_error_format, getString(R.string.settings_auto_backup), error.message ?: getString(R.string.main_error_unknown)),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                }

                // 提醒暂停状态、权限检查与小组件检查仅设置页使用，移入 Screen.SETTINGS 分支按需计算，
                // 避免主课表页每次翻周都在主线程读 SharedPreferences 或做 AppWidgetManager IPC。

                val stagedImport = model.stagedCourseImport
                LaunchedEffect(stagedImport, currentScreenOrdinal, editing) {
                    if (editing) return@LaunchedEffect
                    if (stagedImport != null) {
                        currentScreenOrdinal = Screen.IMPORT_CONFIRM.ordinal
                    } else if (currentScreen() == Screen.IMPORT_CONFIRM) {
                        currentScreenOrdinal = if (aiImportOrigin && aiConversionResult != null) Screen.AI_CONVERT.ordinal else Screen.MAIN.ordinal
                        aiImportOrigin = false
                    } else if (currentScreen() == Screen.SETTINGS && aiConversionResult != null) {
                        aiConversionResult = null
                    }
                }

                val activeTable = state.activeTable
                val navigateBack: () -> Unit = {
                    val screen = currentScreen()
                    when (screen) {
                        Screen.IMPORT_CONFIRM -> {
                            model.clearStagedCourseImport()
                            currentScreenOrdinal = if (aiImportOrigin && aiConversionResult != null) Screen.AI_CONVERT.ordinal else Screen.MAIN.ordinal
                            aiImportOrigin = false
                        }
                        Screen.COURSE_DETAIL -> closeCourseDetail()
                        else -> screen.backDestination(detailOrigin(), calendarOrigin())
                            ?.let { currentScreenOrdinal = it.ordinal }
                    }
                }
                BackHandler(enabled = !editing && currentScreen().backDestination(detailOrigin(), calendarOrigin()) != null) {
                    navigateBack()
                }
                fun runAfterConflictCheck(candidate: Course, comparisonCourses: List<Course>, includeIdentical: Boolean = false, action: () -> Unit) {
                    val conflicts = CourseImportAnalyzer.findConflicts(comparisonCourses, candidate, includeIdentical = includeIdentical)
                    if (conflicts.isEmpty()) {
                        action()
                    } else {
                        pendingConflictChange = PendingConflictChange(candidate.courseName, conflicts, action)
                    }
                }
                val locateToday: () -> Unit = {
                    scheduleFocusedDay = today.dayOfWeek.value
                    model.locateToday()
                }
                LaunchedEffect(state.isLoading, requestedShortcutAction.value, editing) {
                    if (state.isLoading || editing) return@LaunchedEffect
                    when (requestedShortcutAction.value) {
                        AppShortcuts.ACTION_TODAY -> {
                            AppShortcuts.reportUsed(this@MainActivity, AppShortcuts.ACTION_TODAY)
                            locateToday()
                            currentScreenOrdinal = Screen.MAIN.ordinal
                        }
                        AppShortcuts.ACTION_ADD_COURSE -> {
                            AppShortcuts.reportUsed(this@MainActivity, AppShortcuts.ACTION_ADD_COURSE)
                            currentScreenOrdinal = Screen.MAIN.ordinal
                            addCoursePresetDay = today.dayOfWeek.value
                            addCoursePresetPeriod = 0
                            showAddDialog = true
                        }
                    }
                    requestedShortcutAction.value = null
                }
                val offerUndo: (CourseSeriesUndo, String) -> Unit = { undo, message ->
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        if (snackbarHostState.showSnackbar(message, actionLabel = getString(R.string.main_snackbar_action_undo), withDismissAction = true) == SnackbarResult.ActionPerformed) {
                            model.updateCourses(undo::restore, onError = ::showSaveError)
                        }
                    }
                }

                pendingDeleteSeriesKey?.let { deletingKey ->
                    // 拆周后的系列有多条记录：删除必须以详情页正在显示的那一条为准。
                    val deleting = selectedCourse?.takeIf { it.seriesKey == deletingKey }
                        ?: state.courses.occurrence(deletingKey, selectedCourseOccurrenceKey, selectedCourseOccurrenceWeek)
                    deleting?.let {
                    DetailDeleteConfirmDialog(
                        courseName = deleting.courseName,
                        week = selectedCourseOccurrenceWeek,
                        onConfirm = {
                            val previous = state.courses
                            val week = selectedCourseOccurrenceWeek
                            val seriesKey = deleting.seriesKey
                            val after = CourseSeriesOperations.deleteWeek(previous, seriesKey, week)
                            pendingDeleteSeriesKey = null
                            model.updateCourses(
                                transform = { courses -> CourseSeriesOperations.deleteWeek(courses, seriesKey, week) },
                                onComplete = {
                                    closeCourseDetail()
                                    offerUndo(
                                        CourseSeriesUndo.capture(previous, after, seriesKey),
                                        getString(R.string.main_snackbar_removed_from_week, week, deleting.courseName)
                                    )
                                },
                                onError = ::showSaveError
                            )
                        },
                        onDismiss = { pendingDeleteSeriesKey = null }
                    )
                }
                }

                if (showEncryptedExportDialog) {
                    EncryptedExportPasswordDialog(
                        onConfirm = { password ->
                            pendingEncryptedExportPassword?.fill('\u0000')
                            pendingEncryptedExportPassword = password.toCharArray()
                            showEncryptedExportDialog = false
                            encryptedBackupExportLauncher.launch("JaySay课表-密码加密备份-${LocalDate.now()}.json")
                        },
                        onDismiss = { showEncryptedExportDialog = false }
                    )
                }

                pendingEncryptedBackupImport.value?.let { uri ->
                    EncryptedImportPasswordDialog(
                        onConfirm = { password ->
                            pendingEncryptedBackupImport.value = null
                            fileTransfer.handleBackupImport(uri, password.toCharArray())
                        },
                        onDismiss = { pendingEncryptedBackupImport.value = null }
                    )
                }

                pendingBackupRestore.value?.let { backup ->
                    BackupRestoreConfirmDialog(
                        backup = backup,
                        currentTables = state.tables,
                        onConfirm = {
                            pendingBackupRestore.value = null
                            model.restoreBackup(
                                backup,
                                onComplete = { Toast.makeText(this@MainActivity, getString(R.string.main_toast_backup_restored), Toast.LENGTH_LONG).show() },
                                onError = { showError(getString(R.string.main_toast_restore_failed), it) }
                            )
                        },
                        onDismiss = { pendingBackupRestore.value = null }
                    )
                }

                fun submitChange(edited: Course, week: Int, scope: CourseEditScope, fromEditor: Boolean, dualGrid: Boolean = false) {
                    val previous = state.courses
                    val change = CourseChange(previous, week, edited, scope)
                    val crossWeek = !fromEditor && week !in change.candidate.weeks
                    runAfterConflictCheck(change.candidate, change.comparison, crossWeek) {
                        val current = model.state
                        if (!current.isReadOnly && current.activeTableIndex == state.activeTableIndex &&
                            current.activeTable == activeTable && current.currentWeek == state.currentWeek) {
                            val saved = change.candidate
                            model.updateCourses({ courses ->
                                check(courses == previous) { getString(R.string.course_move_stale) }
                                change.applyTo(courses)
                            }, onComplete = {
                                if (crossWeek) {
                                    val targetWeek = saved.weeks.single()
                                    val currentWeek = model.state.currentWeek
                                    val lastVisibleWeek = if (dualGrid) currentWeek + 1 else currentWeek
                                    if (targetWeek !in currentWeek..lastVisibleWeek) model.setWeek(targetWeek)
                                }
                                if (crossWeek && selectedCourseSeriesKey == saved.seriesKey && selectedCourseOccurrenceWeek == week && makeupId == null) {
                                    selectedCourseOccurrenceWeek = saved.weeks.single()
                                    selectedCourseOccurrenceKey = saved.uniqueKey
                                } else if (fromEditor || !crossWeek && selectedCourseSeriesKey == saved.seriesKey && selectedCourseOccurrenceWeek in saved.weeks) {
                                    if (fromEditor) selectedCourseOccurrenceWeek = change.week.takeIf { it in saved.weeks }
                                        ?: saved.weeks.firstOrNull() ?: change.week
                                    selectedCourseOccurrenceKey = saved.uniqueKey
                                }
                                showEditDialog = false
                                editingSeriesKey = null
                                offerUndo(CourseSeriesUndo.capture(previous, model.state.courses, saved.seriesKey),
                                    if (crossWeek) getString(R.string.move_saved, saved.courseName, week, saved.weeks.single())
                                    else getString(R.string.main_snackbar_course_updated, saved.courseName))
                            }, onError = ::showSaveError)
                        }
                    }
                }

                pendingMove?.let { (moved, fromWeek) ->
                    MoveScopeDialog(moved, fromWeek, onDismiss = { pendingMove = null }) { scope ->
                        pendingMove = null
                        submitChange(moved, fromWeek, scope, false)
                    }
                }

                if (showEditDialog && editTarget != null) {
                    val selected = editTarget
                    val oldSeriesKey = selected.seriesKey
                    val editorCourse = selected.forSeriesEdit(state.courses)
                    CourseEditDialog(course = editorCourse, totalWeeks = activeTable.totalWeeks,
                        currentWeek = editingAnchorWeek, maxPeriods = activeTable.periods.size,
                        onSave = { updated, scope ->
                            submitChange(updated.copy(seriesId = oldSeriesKey), editingAnchorWeek, scope, true)
                        },
                        onDelete = { scope ->
                            val week = editingAnchorWeek
                            val deletedName = selected.courseName
                            val previous = state.courses
                            // 删除必须和保存用同一个范围：只删这一周／本周及以后／整门课程全部周次。
                            val deleteOperation: (List<Course>) -> List<Course> = { courses ->
                                when (scope) {
                                    CourseEditScope.ALL_WEEKS ->
                                        CourseSeriesOperations.deleteAll(courses, oldSeriesKey)
                                    CourseEditScope.FROM_CURRENT_WEEK ->
                                        CourseSeriesOperations.deleteFromWeekOnward(courses, oldSeriesKey, week)
                                    CourseEditScope.CURRENT_WEEK ->
                                        CourseSeriesOperations.deleteWeek(courses, oldSeriesKey, week)
                                }
                            }
                            val after = deleteOperation(previous)
                            model.updateCourses(deleteOperation, onComplete = {
                                showEditDialog = false; editingSeriesKey = null
                                if (currentScreen() == Screen.COURSE_DETAIL) closeCourseDetail()
                                offerUndo(
                                    CourseSeriesUndo.capture(previous, after, oldSeriesKey),
                                    when (scope) {
                                        CourseEditScope.ALL_WEEKS ->
                                            getString(R.string.main_snackbar_deleted_all_weeks, deletedName)
                                        CourseEditScope.FROM_CURRENT_WEEK ->
                                            getString(R.string.main_snackbar_removed_from_week_onward, week, deletedName)
                                        CourseEditScope.CURRENT_WEEK ->
                                            getString(R.string.main_snackbar_removed_from_week, week, deletedName)
                                    }
                                )
                            }, onError = ::showSaveError)
                        },
                        onDismiss = { showEditDialog = false; editingSeriesKey = null })
                }

                if (showAddDialog) {
                    CourseEditDialog(course = null, totalWeeks = activeTable.totalWeeks,
                        currentWeek = state.currentWeek,
                        maxPeriods = activeTable.periods.size,
                        initialDay = addCoursePresetDay.takeIf { it > 0 } ?: 1,
                        initialStartPeriod = addCoursePresetPeriod.takeIf { it > 0 } ?: 1,
                        onSave = { c, _ ->
                            val saveAction = {
                                model.updateCourses({ it + c }, onComplete = {
                                    showAddDialog = false
                                    addCoursePresetDay = 0
                                    addCoursePresetPeriod = 0
                                    coroutineScope.launch { snackbarHostState.showSnackbar(getString(R.string.main_snackbar_course_added, c.courseName)) }
                                }, onError = ::showSaveError)
                            }
                            runAfterConflictCheck(c, state.courses, action = saveAction)
                        }, onDelete = null, onDismiss = {
                            showAddDialog = false
                            addCoursePresetDay = 0
                            addCoursePresetPeriod = 0
                        })
                }

                // 保持在编辑/新增弹窗之后组合，确保冲突确认始终位于最上层。
                pendingConflictChange?.let { pending ->
                    ConflictConfirmDialog(
                        pending = pending,
                        onDismiss = { pendingConflictChange = null }
                    )
                }

                if (showPasteImportDialog) {
                    PasteImportDialog(
                        totalWeeks = state.activeTable.totalWeeks,
                        onParsed = { result ->
                            model.stageCourseImport(result)
                            showPasteImportDialog = false
                        },
                        onParseFailed = { message ->
                            Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                        },
                        onDismiss = { showPasteImportDialog = false }
                    )
                }

                CompositionLocalProvider(
                    LocalTodayState provides todayState,
                    LocalCurrentMinuteState provides currentMinuteState
                ) {
                BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                    .then(if (editing) Modifier.clearAndSetSemantics {} else Modifier)) {
                    val density = LocalDensity.current
                    val safe = WindowInsets.safeDrawing
                    val direction = LocalLayoutDirection.current
                    val sideInsets = with(density) { (safe.getLeft(this, direction) + safe.getRight(this, direction)).toDp() }
                    val layout = scheduleLayout((maxWidth - sideInsets).value, density.fontScale, state.preferences.hideTimeSlots, activeTable.viewMode)
                    val parallel = layout.mode != PaneMode.SINGLE
                    val darkBackground = MaterialTheme.colorScheme.background.luminance() < 0.4f
                    if (parallel && customBackground != null) {
                        CustomBackgroundImage(customBackground)
                        if (state.preferences.customBackgroundOverlayEnabled) {
                            Box(
                                Modifier.fillMaxSize().background(
                                    if (darkBackground) Color.Black.copy(alpha = 0.48f)
                                    else Color.White.copy(alpha = 0.42f)
                                )
                            )
                        }
                    }
                    LaunchedEffect(parallel, currentScreenOrdinal) {
                        if (parallel) HeroRegistry.discardFlight()
                        else if (currentScreen() != Screen.COURSE_DETAIL) HeroRegistry.onLeaveDetail()
                    }
                    val startInset = safe.asPaddingValues().calculateStartPadding(direction)
                    val leftWidth = if (parallel) layout.leftWidth.dp + startInset else maxWidth
                    val homeInsets = if (parallel) Modifier.consumeWindowInsets(safe.only(WindowInsetsSides.End)) else Modifier
                    val paneInsets = if (parallel) Modifier.consumeWindowInsets(safe.only(WindowInsetsSides.Start)) else Modifier
                    val next = previewWeek(state.currentWeek, activeTable.totalWeeks)
                    // 只重置滚动值。这里切换可移动的 key 组会使后续 AnimatedContent 继续使用旧页面闭包。
                    val activeKey = state.tableKeys[state.activeTableIndex]
                    val gridScroll = rememberSaveable(activeKey, next, saver = ScrollState.Saver) { ScrollState(0) }
                    val listScroll = rememberSaveable(activeKey, next, saver = ScrollState.Saver) { ScrollState(0) }
                    val dualGrid = layout.mode == PaneMode.GRIDS && next != null && state.courses.isNotEmpty()
                    AnimatedVisibility(
                        visible = parallel || currentScreen() == Screen.MAIN,
                        modifier = if (dualGrid) Modifier.fillMaxSize() else Modifier.width(leftWidth).fillMaxHeight().then(homeInsets),
                        enter = fadeIn(Motion.eased(160)), exit = fadeOut(Motion.exitEased(130))
                    ) {
                        screenStateHolder.SaveableStateProvider("home") {
                            CourseTableScreen(
                                courses = state.courses,
                                currentWeek = state.currentWeek,
                                tableName = activeTable.name,
                                onImportClick = {
                                    importLauncher.launch(
                                        arrayOf(
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "application/vnd.ms-excel",
                                            "application/octet-stream"
                                        )
                                    )
                                },
                                onCourseClick = { openCourseDetail(it, Screen.MAIN, null) },
                                onWeekCourseClick = { course, week -> openCourseDetail(course, Screen.MAIN, week) },
                                moveContext = remember(changeContext, constraints, density, direction) { Any() },
                                onCourseMove = { course, fromWeek, targetWeek ->
                                    val moved = course.forSeriesEdit(state.courses)
                                    if (!state.isReadOnly && fromWeek in moved.weeks) {
                                        if (targetWeek != fromWeek) {
                                            submitChange(course.copy(weeks = listOf(targetWeek)), fromWeek, CourseEditScope.CURRENT_WEEK, false, dualGrid)
                                        } else if (moved.weeks.size > 1) pendingMove = moved to fromWeek
                                        else submitChange(moved, fromWeek, CourseEditScope.CURRENT_WEEK, false, dualGrid)
                                    }
                                },
                                parallel = parallel,
                                selectedWeek = selectedCourseOccurrenceWeek,
                                selectedKey = selectedCourseOccurrenceKey.takeIf { currentScreen() == Screen.COURSE_DETAIL },
                                onWeekChange = model::setWeek,
                                onSettingsClick = { currentScreenOrdinal = Screen.SETTINGS.ordinal },
                                onCalendarContextClick = {
                                    calendarOriginOrdinal = Screen.MAIN.ordinal
                                    currentScreenOrdinal = Screen.CALENDAR.ordinal
                                },
                                onTableMenuClick = { currentScreenOrdinal = Screen.TABLE_MANAGE.ordinal },
                                onAddCourseClick = { addCoursePresetDay = 0; addCoursePresetPeriod = 0; showAddDialog = true },
                                onAddCourseAt = { day, period ->
                                    addCoursePresetDay = day
                                    addCoursePresetPeriod = period
                                    showAddDialog = true
                                },
                                onLocateToday = { locateToday(); currentScreenOrdinal = Screen.MAIN.ordinal },
                                periodTimes = activeTable.periods,
                                semesterStart = activeTable.semesterStart,
                                totalWeeks = activeTable.totalWeeks,
                                excludedWeeks = activeTable.excludedWeeks,
                                dateExceptions = activeTable.dateExceptions,
                                weekLabels = activeTable.weekLabels,
                                customBackground = customBackground,
                                customBackgroundOverlayEnabled = state.preferences.customBackgroundOverlayEnabled,
                                // 课程卡片信息层级固定，移除重复的“精简卡片”开关。
                                weekCardCompactInfo = false,
                                hideTimeSlots = state.preferences.hideTimeSlots,
                                viewMode = activeTable.viewMode,
                                onViewModeChange = { model.setScheduleViewMode(it, ::showSaveError) },
                                focusedDay = scheduleFocusedDay,
                                onFocusedDayChange = { scheduleFocusedDay = it.coerceIn(1, 7) },
                                onAgendaClick = { currentScreenOrdinal = Screen.AGENDA.ordinal },
                                readOnlyMessage = state.persistentDataError,
                                onRecoveryClick = { currentScreenOrdinal = Screen.SETTINGS.ordinal },
                                renderBackground = !parallel,
                                previewScroll = gridScroll.takeIf { dualGrid },
                                previewVisible = currentScreen() == Screen.MAIN
                            )
                        }
                    }
                    if (parallel) VerticalDivider(
                        modifier = Modifier.padding(start = leftWidth),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )
                    AnimatedContent(
                        targetState = currentScreen(),
                        modifier = Modifier.fillMaxSize().padding(start = if (parallel) leftWidth + 1.dp else 0.dp)
                            .then(paneInsets).clipToBounds(),
                        transitionSpec = {
                            when (resolveNavTransition(initialState, targetState)) {
                                NavTransitionDirection.HERO_ENTER ->
                                    (fadeIn(Motion.eased(160)) +
                                        scaleIn(Motion.momentum(), 0.93f, TransformOrigin(0.5f, 0.14f))) togetherWith
                                        (fadeOut(Motion.exitEased(130)) +
                                            scaleOut(Motion.page(), 0.96f, TransformOrigin.Center))
                                NavTransitionDirection.HERO_EXIT ->
                                    (fadeIn(Motion.eased(160)) +
                                        scaleIn(Motion.page(), 0.96f, TransformOrigin.Center)) togetherWith
                                        (fadeOut(Motion.exitEased(130)) +
                                            scaleOut(Motion.page(), 0.93f, TransformOrigin(0.5f, 0.14f)))
                                NavTransitionDirection.PUSH ->
                                    (slideInHorizontally(Motion.page()) { (it * 0.28f).toInt() } +
                                        fadeIn(Motion.eased(Motion.DURATION_SHORT))) togetherWith
                                        (slideOutHorizontally(Motion.page()) { (-it * 0.10f).toInt() } +
                                            scaleOut(Motion.page(), 0.97f) + fadeOut(Motion.exitEased(120)))
                                NavTransitionDirection.POP ->
                                    (slideInHorizontally(Motion.page()) { (-it * 0.10f).toInt() } +
                                        scaleIn(Motion.page(), 0.97f) + fadeIn(Motion.eased(160))) togetherWith
                                        (slideOutHorizontally(Motion.page()) { (it * 0.28f).toInt() } +
                                            fadeOut(Motion.exitEased(120)))
                            }
                        },
                        label = "screen"
                    ) { screen ->
                        screenStateHolder.SaveableStateProvider(screen.name) {
                        Box(Modifier.fillMaxSize().testTag("page-${screen.name}")) {
                        when (screen) {
                            Screen.SETTINGS -> {
                                val reminderPauseStatus = remember(
                                    today, reminderStatusTick.intValue,
                                    state.activeTableIndex,
                                    state.currentWeek
                                ) {
                                    ReminderSuppression.activeLabel(
                                        this@MainActivity,
                                        state.activeTableIndex,
                                        state.currentWeek,
                                        today
                                    )
                                }
                                val reminderBlockers = if (state.preferences.reminderEnabled) {
                                    remember(reminderStatusTick.intValue) {
                                        ReminderPermissions.blockers(this@MainActivity)
                                    }
                                } else emptyList()
                                val widgetPresent = remember(reminderStatusTick.intValue) {
                                    CourseWidgetProvider.anyWidgetPresent(this@MainActivity)
                                }
                                SettingsScreen(
                                tableData = state.activeTable,
                                preferences = state.preferences,
                                onUpdatePrefs = { prefs ->
                                    model.updatePreferences(prefs, ::showSaveError)
                                    // Android 13+ 开启提醒时请求通知权限（拒绝后仍可用，通知由系统设置控制）。
                                    if (prefs.reminderEnabled &&
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(
                                            this@MainActivity,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                customBackground = customBackground,
                                onChooseCustomBackground = { backgroundImageLauncher.launch("image/*") },
                                onClearCustomBackground = {
                                    coroutineScope.launch {
                                        runCatching { CustomBackgroundStore.clear(this@MainActivity) }
                                            .onSuccess {
                                                model.updatePreferences(
                                                    state.preferences.copy(customBackgroundRevision = 0L),
                                                    ::showSaveError
                                                )
                                                Toast.makeText(this@MainActivity, getString(R.string.main_toast_default_background_restored), Toast.LENGTH_SHORT).show()
                                            }
                                            .onFailure { showError(getString(R.string.main_toast_default_background_restore_failed), it) }
                                    }
                                },
                                onUpdateTable = { model.updateActiveTable(it, ::showSaveError) },
                                onExportBackup = { sanitized ->
                                    val suffix = if (sanitized) "脱敏副本" else "完整备份"
                                    val fileName = "JaySay课表-$suffix-${LocalDate.now()}.json"
                                    if (sanitized) sanitizedBackupExportLauncher.launch(fileName)
                                    else fullBackupExportLauncher.launch(fileName)
                                },
                                onExportEncryptedBackup = { showEncryptedExportDialog = true },
                                onImportBackup = {
                                    backupImportLauncher.launch(arrayOf("application/json", "text/json", "text/plain"))
                                },
                                onPasteImport = { showPasteImportDialog = true },
                                onExportCalendar = {
                                    icsExportLauncher.launch("JaySay课表-日历-${LocalDate.now()}.ics")
                                },
                                onExportExcelTemplate = {
                                    excelTemplateExportLauncher.launch("JaySay课表-导入模板.xlsx")
                                },
                                onOpenAiExcelConvert = {
                                    aiConversionResult = null
                                    currentScreenOrdinal = Screen.AI_CONVERT.ordinal
                                },
                                onExportDiagnostics = {
                                    diagnosticsExportLauncher.launch("JaySay课表-脱敏诊断-${LocalDate.now()}.txt")
                                },
                                onOpenHistory = { currentScreenOrdinal = Screen.HISTORY.ordinal },
                                onOpenCalendarExceptions = {
                                    calendarOriginOrdinal = Screen.SETTINGS.ordinal
                                    currentScreenOrdinal = Screen.CALENDAR.ordinal
                                },
                                reminderPauseStatus = reminderPauseStatus,
                                onClearReminderPause = {
                                    ReminderSuppression.clear(this@MainActivity)
                                    coroutineScope.launch(Dispatchers.IO) {
                                        ReminderScheduler.rescheduleAll(this@MainActivity, state.tables, state.preferences)
                                    }
                                    Toast.makeText(this@MainActivity, getString(R.string.main_toast_reminder_pause_cleared), Toast.LENGTH_SHORT).show()
                                },
                                reminderBlockers = reminderBlockers,
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onOpenExactAlarmSettings = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        startActivity(
                                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                                data = ("package:" + packageName).toUri()
                                            }
                                        )
                                    }
                                },
                                onOpenChannelSettings = {
                                    startActivity(
                                        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                                            putExtra(Settings.EXTRA_CHANNEL_ID, ReminderScheduler.CHANNEL_ID)
                                            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                                        }
                                    )
                                },
                                onOpenAutostartSettings = {
                                    AutostartHelper.launch(this@MainActivity)
                                },
                                widgetPresent = widgetPresent,
                                onChooseAutoBackupLocation = {
                                    autoBackupLocationLauncher.launch("JaySay课表-自动备份.json")
                                },
                                tablesCount = state.tables.size,
                                readOnlyMessage = state.persistentDataError,
                                onBack = navigateBack
                                )
                            }

                            Screen.AI_CONVERT -> AiExcelConvertScreen(
                                totalWeeks = state.activeTable.totalWeeks,
                                canImport = state.persistentDataError == null,
                                initialResult = aiConversionResult,
                                onResultChanged = { aiConversionResult = it },
                                onImport = { courses ->
                                    aiImportOrigin = true
                                    model.stageCourseImport(ExcelParser.ParseResult(courses, emptyList()))
                                },
                                onBack = navigateBack
                            )

                            Screen.IMPORT_CONFIRM -> {
                                stagedImport?.let { importResult ->
                                    val existing = state.courses
                                    val preview = key(importResult, existing) {
                                        produceState<ImportPreview?>(null) {
                                            value = withContext(Dispatchers.Default) {
                                                CourseImportAnalyzer.analyze(existing, importResult.courses) { ensureActive() }
                                            }
                                        }.value
                                    }
                                    if (preview == null) {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator()
                                        }
                                    } else ImportConfirmScreen(
                                        preview = preview,
                                        warnings = importResult.errors,
                                        sources = importResult.sources,
                                        onConfirm = { selected ->
                                            model.importCourses(selected, onComplete = { result ->
                                                model.clearStagedCourseImport()
                                                aiConversionResult = null
                                                aiImportOrigin = false
                                                locateToday()
                                                currentScreenOrdinal = Screen.MAIN.ordinal
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    getString(R.string.main_toast_import_done, result.added, result.merged, result.skipped),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }, onError = ::showSaveError)
                                        },
                                        onCancel = {
                                            model.clearStagedCourseImport()
                                            locateToday()
                                            currentScreenOrdinal = if (aiImportOrigin && aiConversionResult != null) Screen.AI_CONVERT.ordinal else Screen.MAIN.ordinal
                                            aiImportOrigin = false
                                        }
                                    )
                                }
                            }

                            Screen.TABLE_MANAGE -> {
                                val management = model.state
                                TableManageScreen(
                                    tables = management.tables,
                                    tableKeys = management.tableKeys,
                                    activeIndex = management.activeTableIndex,
                                    onSelect = { idx ->
                                        model.selectTable(idx, ::showSaveError)
                                        currentScreenOrdinal = Screen.MAIN.ordinal
                                    },
                                    onDelete = { model.deleteTable(it, ::showSaveError) },
                                    onAdd = { model.addTable(::showSaveError) },
                                    onRename = { idx, name -> model.renameTable(idx, name, ::showSaveError) },
                                    onDuplicate = { model.duplicateTable(it, ::showSaveError) },
                                    onArchive = { index, archived -> model.setTableArchived(index, archived, ::showSaveError) },
                                    onBack = navigateBack
                                )
                            }

                            Screen.AGENDA -> Scaffold(
                                topBar = {
                                    AppTopBar(
                                        title = stringResource(R.string.main_topbar_title_agenda),
                                        navigationIcon = {
                                            IconButton(onClick = navigateBack) {
                                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.main_action_back))
                                            }
                                        }
                                    )
                                }
                            ) { padding ->
                                AgendaScreen(
                                    courses = state.courses,
                                    periodTimes = activeTable.periods,
                                    semesterStart = activeTable.semesterStart,
                                    totalWeeks = activeTable.totalWeeks,
                                    excludedWeeks = activeTable.excludedWeeks,
                                    dateExceptions = activeTable.dateExceptions,
                                    onCourseClick = { instance ->
                                        if (instance.week > 0) openCourseDetail(instance.course, Screen.AGENDA, instance.week)
                                        else {
                                            val week = TimeUtils.semesterWeekOf(activeTable.semesterStart, instance.date)
                                            openCourseDetail(instance.course.copy(dayOfWeek = instance.date.dayOfWeek.value), Screen.AGENDA, week)
                                        }
                                    },
                                    modifier = Modifier.padding(padding)
                                )
                            }

                            Screen.HISTORY -> HistoryScreen(
                                snapshots = model.historySnapshots,
                                onRefresh = { model.refreshHistory(::showSaveError) },
                                onPreview = { id, callback -> model.previewHistory(id, callback, ::showSaveError) },
                                onRestore = { id ->
                                    model.restoreHistory(id, onComplete = {
                                        Toast.makeText(this@MainActivity, getString(R.string.main_toast_history_restored), Toast.LENGTH_SHORT).show()
                                        currentScreenOrdinal = Screen.MAIN.ordinal
                                    }, onError = ::showSaveError)
                                },
                                onBack = { currentScreenOrdinal = Screen.SETTINGS.ordinal }
                            )

                            Screen.CALENDAR -> CalendarExceptionScreen(
                                tableData = activeTable,
                                onUpdate = { model.updateActiveTable(it, ::showSaveError) },
                                onBack = { currentScreenOrdinal = calendarOrigin().ordinal }
                            )

                            Screen.COURSE_DETAIL -> selectedCourse?.let { course ->
                                CourseDetailScreen(
                                    course = course,
                                    occurrenceWeek = selectedCourseOccurrenceWeek.takeIf { parallel || it != state.currentWeek },
                                    allCourses = state.courses,
                                    onClose = closeCourseDetail,
                                    onEdit = if (!canModify) null else { editing ->
                                        editingSeriesKey = editing.seriesKey
                                        editingOccurrenceKey = editing.uniqueKey
                                        editingAnchorWeek = selectedCourseOccurrenceWeek
                                        showEditDialog = true
                                    },
                                    onDelete = if (!canModify) null else ({ pendingDeleteSeriesKey = course.seriesKey })
                                )
                            }

                            Screen.MAIN -> if (parallel && !dualGrid) {
                                Surface(
                                    Modifier.fillMaxSize(),
                                    color = if (customBackgroundActive) Color.Transparent else MaterialTheme.colorScheme.background
                                ) {
                                    NextWeekPane(
                                        table = activeTable,
                                        week = next,
                                        scroll = listScroll
                                    ) { course, week ->
                                        openCourseDetail(course, Screen.MAIN, week)
                                    }
                                }
                            }
                        }
                        }
                        }
                        }
                    if (!parallel) HeroOverlay()
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp),
                        snackbar = { snackbarData ->
                            // Material 默认使用 inverseSurface，容易造成浅/深色模式观感反转；
                            // 撤销提示改用品牌语义色，并让操作按钮始终保持足够对比度。
                            val dark = MaterialTheme.colorScheme.background.luminance() < 0.4f
                            Snackbar(
                                snackbarData = snackbarData,
                                shape = AppShapes.medium,
                                containerColor = if (dark) MaterialTheme.colorScheme.surfaceVariant
                                else MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                actionColor = MaterialTheme.colorScheme.primary,
                                dismissActionContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.border(
                                    0.8.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = if (dark) 0.55f else 0.28f),
                                    AppShapes.medium
                                )
                            )
                        }
                    )
                }
                }
            }
        }
    }

    private fun showSaveError(error: Throwable) = showError(getString(R.string.main_toast_save_failed), error)

    override fun onResume() {
        super.onResume()
        // 用户可能刚从系统设置授予/撤销通知或精确闹钟权限，刷新提醒状态提示。
        reminderStatusTick.intValue++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureCourseRequest(intent)
    }

    private fun captureCourseRequest(intent: Intent?) {
        requestedCourseSeries.value = intent?.getStringExtra(ReminderScheduler.EXTRA_SERIES_KEY)
        requestedTableIndex.intValue = intent?.getIntExtra(ReminderScheduler.EXTRA_TABLE_INDEX, -1) ?: -1
        requestedShortcutAction.value = intent?.action?.takeIf {
            it == AppShortcuts.ACTION_TODAY || it == AppShortcuts.ACTION_ADD_COURSE
        }
    }

    private fun showError(prefix: String, error: Throwable) {
        val reason = if (error is LastLiveTableException) getString(R.string.table_last_live_required)
            else error.message ?: getString(R.string.main_error_unknown)
        Toast.makeText(this, getString(R.string.main_error_format, prefix, reason), Toast.LENGTH_LONG).show()
    }
}
