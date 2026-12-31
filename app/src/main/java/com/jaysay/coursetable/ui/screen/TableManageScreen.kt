package com.jaysay.coursetable.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.repository.TableData
import com.jaysay.coursetable.ui.components.AppButton as Button
import com.jaysay.coursetable.ui.components.AppDropdownMenu
import com.jaysay.coursetable.ui.components.AppDropdownMenuItem
import com.jaysay.coursetable.ui.components.AppIconButton as IconButton
import com.jaysay.coursetable.ui.components.AppModalBottomSheet as ModalBottomSheet
import com.jaysay.coursetable.ui.components.AppPanel
import com.jaysay.coursetable.ui.components.AppTextButton as TextButton
import com.jaysay.coursetable.ui.components.AppTextField as OutlinedTextField
import com.jaysay.coursetable.ui.components.AppTopBar
import com.jaysay.coursetable.ui.components.ConfirmationSheetTitle
import com.jaysay.coursetable.ui.components.rememberSheetDismiss
import com.jaysay.coursetable.ui.theme.*

private class TableReference(private val table: TableData) {
    override fun equals(other: Any?) = other is TableReference && table === other.table
    override fun hashCode() = System.identityHashCode(table)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TableManageScreen(
    tables: List<TableData>,
    activeIndex: Int,
    onSelect: (Int) -> Unit,
    onDelete: (Int) -> Unit,
    onAdd: () -> Unit,
    onRename: (Int, String) -> Unit,
    onDuplicate: (Int) -> Unit,
    onArchive: (Int, Boolean) -> Unit,
    onBack: () -> Unit,
    tableKeys: List<Any> = tables.map(::TableReference)
) {
    BackHandler(onBack = onBack)
    val liveCount = tables.count { !it.archived }
    var pendingDelete by remember { mutableStateOf<Pair<Any, TableData>?>(null) }

    pendingDelete?.let { (target, table) ->
        key(target) {
            var closing by remember { mutableStateOf(false) }
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val dismiss = rememberSheetDismiss(sheetState)
            // 与课程详情的删除确认保持同一材质：底部抽屉 + AppShapes.sheet + 整宽操作按钮。
            ModalBottomSheet(
                onDismissRequest = { pendingDelete = null },
                sheetState = sheetState,
                shape = AppShapes.sheet,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                        .padding(horizontal = AppSpacing.screenH).padding(bottom = AppSpacing.xl),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ConfirmationSheetTitle(
                        Icons.Rounded.DeleteOutline, MaterialTheme.colorScheme.error,
                        stringResource(R.string.table_delete_dialog_title)
                    )
                    Text(
                        stringResource(R.string.table_delete_dialog_message, table.name, table.courses.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            if (!closing) {
                                closing = true
                                // 确认即交给 ViewModel，收起动画与写盘并行，不能让手势中断吞掉删除。
                                val index = tableKeys.indexOf(target)
                                if (index >= 0) onDelete(index)
                                dismiss { pendingDelete = null }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = AppShapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text(stringResource(R.string.table_delete_confirm))
                    }
                    TextButton(
                        onClick = {
                            if (!closing) {
                                closing = true
                                dismiss { pendingDelete = null }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.table_cancel))
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.table_manage_title),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.table_nav_back)) } }
            )
        }
    ) { pad ->
        Column(
            modifier = Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState())
                .padding(horizontal = AppSpacing.screenH, vertical = AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            tables.forEachIndexed { idx, table ->
                val rowKey = tableKeys[idx]
                key(rowKey) {
                    var editing by remember { mutableStateOf(false) }
                    var editName by remember { mutableStateOf(table.name) }

                    val rowInteraction = remember { MutableInteractionSource() }
                    AppPanel(
                        modifier = Modifier.pressScale(rowInteraction, 0.97f),
                        selected = idx == activeIndex,
                        animateSelection = true
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .semantics { selected = idx == activeIndex }
                                .clickable(
                                    interactionSource = rowInteraction,
                                    indication = null,
                                    enabled = !table.archived
                                ) { onSelect(idx) }
                                .padding(start = AppSpacing.cardInner, end = 8.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (idx == activeIndex) Icons.Rounded.CheckCircle else Icons.Rounded.Circle,
                                null,
                                tint = if (idx == activeIndex) MaterialTheme.colorScheme.primary
                                       else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(12.dp))

                            AnimatedContent(
                                targetState = editing,
                                modifier = Modifier.weight(1f),
                                transitionSpec = {
                                    (fadeIn(Motion.eased(160)) togetherWith fadeOut(Motion.exitEased(110)))
                                        .using(SizeTransform { _, _ -> Motion.interactiveCriticallyDamped() })
                                },
                                label = "tableRename"
                            ) { isEditing ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    if (isEditing) {
                                        OutlinedTextField(
                                            value = editName, onValueChange = { editName = it },
                                            singleLine = true, modifier = Modifier.weight(1f)
                                        )
                                        IconButton(modifier = Modifier.size(40.dp), onClick = {
                                            onRename(idx, editName)
                                            editing = false
                                        }) { Icon(Icons.Rounded.Check, stringResource(R.string.table_confirm)) }
                                    } else {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(table.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                                            Text(
                                                stringResource(R.string.table_courses_count, table.courses.size) +
                                                    if (table.archived) stringResource(R.string.table_archived_suffix) else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(modifier = Modifier.size(40.dp), onClick = {
                                            editName = table.name; editing = true
                                        }) { Icon(Icons.Rounded.Edit, stringResource(R.string.table_edit), modifier = Modifier.size(20.dp)) }

                                        TableActions(
                                            archived = table.archived,
                                            canDelete = table.archived || liveCount > 1,
                                            onDuplicate = { onDuplicate(idx) },
                                            onArchive = { onArchive(idx, !table.archived) },
                                            onDelete = { pendingDelete = rowKey to table }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 添加课表按钮
            Button(
                onClick = onAdd,
                modifier = Modifier.fillMaxWidth().height(AppSizes.control),
                shape = AppShapes.medium,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.table_add_table), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun TableActions(
    archived: Boolean,
    canDelete: Boolean,
    onDuplicate: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.overview_more_actions))
        }
        AppDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val duplicate = stringResource(R.string.table_duplicate_table)
            val archive = stringResource(if (archived) R.string.table_unarchive else R.string.table_archive)
            AppDropdownMenuItem(
                text = { Text(duplicate) },
                leadingIcon = { Icon(Icons.Rounded.ContentCopy, duplicate) },
                onClick = { expanded = false; onDuplicate() }
            )
            AppDropdownMenuItem(
                text = { Text(archive) },
                leadingIcon = { Icon(if (archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive, archive) },
                onClick = { expanded = false; onArchive() }
            )
            if (canDelete) {
                val delete = stringResource(R.string.table_delete)
                AppDropdownMenuItem(
                    text = { Text(delete, color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Rounded.Delete, delete, tint = MaterialTheme.colorScheme.error) },
                    onClick = { expanded = false; onDelete() }
                )
            }
        }
    }
}
