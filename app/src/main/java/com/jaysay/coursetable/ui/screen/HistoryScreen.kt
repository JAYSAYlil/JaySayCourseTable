package com.jaysay.coursetable.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.history.CourseSnapshotDiff
import com.jaysay.coursetable.data.history.CourseSnapshotSummary
import com.jaysay.coursetable.ui.components.AppAlertDialog as AlertDialog
import com.jaysay.coursetable.ui.components.AppIconButton as IconButton
import com.jaysay.coursetable.ui.components.AppPanel
import com.jaysay.coursetable.ui.components.AppTextButton as TextButton
import com.jaysay.coursetable.ui.components.AppTopBar
import com.jaysay.coursetable.ui.theme.AppSizes
import com.jaysay.coursetable.ui.theme.AppSpacing
import com.jaysay.coursetable.ui.theme.pressScale
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HistoryScreen(
    snapshots: List<CourseSnapshotSummary>,
    onRefresh: () -> Unit,
    onPreview: (String, (CourseSnapshotDiff) -> Unit) -> Unit,
    onRestore: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var pending by remember { mutableStateOf<Pair<CourseSnapshotSummary, CourseSnapshotDiff>?>(null) }
    LaunchedEffect(Unit) { onRefresh() }

    pending?.let { (snapshot, diff) ->
        AlertDialog(
            onDismissRequest = { pending = null },
            icon = { Icon(Icons.Rounded.History, null) },
            title = { Text(stringResource(R.string.history_restore_title)) },
            text = {
                if (diff.currentUnavailable) {
                    Text(stringResource(R.string.history_current_unavailable, snapshot.tableCount, snapshot.courseCount))
                } else Text(stringResource(R.string.history_restore_summary, diff.addedCourses, diff.modifiedCourses, diff.deletedCourses))
            },
            confirmButton = {
                TextButton(onClick = { pending = null; onRestore(snapshot.id) }) { Text(stringResource(R.string.history_confirm_restore)) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.history_cancel)) } }
        )
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.history_title),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.history_back)) } }
            )
        }
    ) { padding ->
        if (snapshots.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(AppSpacing.screenH), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.history_empty_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = AppSpacing.screenH, vertical = AppSpacing.md),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
            ) {
                items(snapshots, key = CourseSnapshotSummary::id) { snapshot ->
                    val interaction = remember { MutableInteractionSource() }
                    AppPanel(
                        Modifier.pressScale(interaction, 0.97f)
                            .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                                onPreview(snapshot.id) { diff -> pending = snapshot to diff }
                            }
                    ) {
                        Row(Modifier.fillMaxWidth().heightIn(min = AppSizes.control).padding(AppSpacing.cardInner), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(formatSnapshotTime(snapshot.createdAtMillis, stringResource(R.string.history_unknown_time)), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    stringResource(R.string.history_course_summary, snapshot.tableCount, snapshot.courseCount),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                stringResource(R.string.history_preview_restore),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

private val SNAPSHOT_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

private fun formatSnapshotTime(millis: Long, fallback: String): String = runCatching {
    SNAPSHOT_TIME_FORMATTER.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
}.getOrDefault(fallback)
