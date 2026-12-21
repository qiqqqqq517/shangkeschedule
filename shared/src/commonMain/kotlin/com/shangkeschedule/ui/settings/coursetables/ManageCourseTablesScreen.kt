package com.shangkeschedule.ui.settings.coursetables

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shangkeschedule.Destination
import com.shangkeschedule.data.db.main.CourseTable
import com.shangkeschedule.data.repository.CourseTableRepository.DeleteTableOutcome
import com.shangkeschedule.data.repository.CourseTableRepository.DeleteTablePreview
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.ui.components.AppDangerDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.AppEmptyState
import com.shangkeschedule.ui.components.AppTextField
import com.shangkeschedule.ui.components.AppTopAppBar
import com.shangkeschedule.ui.components.ToastManager
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.SettingsPageMaxWidth
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import com.shangkeschedule.ui.theme.claudeReadingSerif
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_back
import shangkeschedule.shared.generated.resources.a11y_new_semester
import shangkeschedule.shared.generated.resources.a11y_save
import shangkeschedule.shared.generated.resources.action_add
import shangkeschedule.shared.generated.resources.action_cancel
import shangkeschedule.shared.generated.resources.action_delete
import shangkeschedule.shared.generated.resources.add_24px
import shangkeschedule.shared.generated.resources.arrow_back_24px
import shangkeschedule.shared.generated.resources.confirm_delete
import shangkeschedule.shared.generated.resources.dialog_text_confirm_delete_with_couple
import shangkeschedule.shared.generated.resources.dialog_text_confirm_delete_with_counts
import shangkeschedule.shared.generated.resources.dialog_title_add_table
import shangkeschedule.shared.generated.resources.dialog_title_edit_table
import shangkeschedule.shared.generated.resources.label_table_name
import shangkeschedule.shared.generated.resources.schedule_24px
import shangkeschedule.shared.generated.resources.semester_archive_eyebrow
import shangkeschedule.shared.generated.resources.semester_copy_name_format
import shangkeschedule.shared.generated.resources.semester_copy_name_format_indexed
import shangkeschedule.shared.generated.resources.status_current_semester
import shangkeschedule.shared.generated.resources.text_no_semesters_hint
import shangkeschedule.shared.generated.resources.title_semester_management
import shangkeschedule.shared.generated.resources.toast_add_table_success
import shangkeschedule.shared.generated.resources.toast_copy_semester_failed
import shangkeschedule.shared.generated.resources.toast_copy_semester_success
import shangkeschedule.shared.generated.resources.toast_couple_create_failed
import shangkeschedule.shared.generated.resources.toast_couple_created
import shangkeschedule.shared.generated.resources.toast_create_table_failed
import shangkeschedule.shared.generated.resources.toast_delete_last_table_failed
import shangkeschedule.shared.generated.resources.toast_delete_scope_changed
import shangkeschedule.shared.generated.resources.toast_delete_table_success
import shangkeschedule.shared.generated.resources.toast_edit_table_success
import shangkeschedule.shared.generated.resources.toast_name_empty
import shangkeschedule.shared.generated.resources.toast_rename_table_failed
import shangkeschedule.shared.generated.resources.toast_switch_table_success
import shangkeschedule.shared.generated.resources.total_tables_count_format

/**
 * 学期管理页：徽标、操作组件与学期卡片已拆入同包独立文件。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageCourseTablesScreen(
    onBack: () -> Unit,
    onNavigate: (Destination) -> Unit = {},
    viewModel: ManageCourseTablesViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    var showAllGroups by remember { mutableStateOf(false) }
    var showAddTableDialog by remember { mutableStateOf(false) }
    var newTableName by remember { mutableStateOf("") }
    var showEditTableDialog by remember { mutableStateOf(false) }
    var editingTableInfo by remember { mutableStateOf<CourseTable?>(null) }
    var editedTableName by remember { mutableStateOf("") }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var tableToDelete by remember { mutableStateOf<CourseTable?>(null) }
    var deletePreview by remember { mutableStateOf<DeleteTablePreview?>(null) }

    val a11yBack = stringResource(Res.string.a11y_back)
    val toastSwitchFormat = stringResource(Res.string.toast_switch_table_success, "PLACEHOLDER")
    val toastCoupleCreated = stringResource(Res.string.toast_couple_created)
    val toastCoupleCreateFailed = stringResource(Res.string.toast_couple_create_failed)
    val toastNameEmpty = stringResource(Res.string.toast_name_empty)
    val toastEditSuccess = stringResource(Res.string.toast_edit_table_success)
    val toastCreateFailed = stringResource(Res.string.toast_create_table_failed)
    val toastRenameFailed = stringResource(Res.string.toast_rename_table_failed)
    val toastDeleteLastFailed = stringResource(Res.string.toast_delete_last_table_failed)
    val toastDeleteScopeChanged = stringResource(Res.string.toast_delete_scope_changed)
    val toastCopyFailed = stringResource(Res.string.toast_copy_semester_failed)

    val activeTableIsCouple = uiState.currentSemester?.let { semester ->
        uiState.currentActiveTableId != null && uiState.currentActiveTableId != semester.table.id
    } ?: false
    val switchThen: (CourseTable?, Destination) -> Unit = { table, dest ->
        coroutineScope.launch {
            if (activeTableIsCouple) {
                uiState.currentSemester?.let { viewModel.switchCourseTableNow(it.table.id) }
            }
            table?.let { viewModel.switchCourseTableNow(it.id) }
            onNavigate(dest)
        }
    }

    // 不可见哨兵字符避免课表名自身含占位串被二次替换
    val nameToken = "\u0000"
    val indexToken = "\u0001"
    val copyNameFormat = stringResource(Res.string.semester_copy_name_format, nameToken)
    val copyNameIndexedFormat =
        stringResource(Res.string.semester_copy_name_format_indexed, nameToken, indexToken)
    val copyToastFormat = stringResource(Res.string.toast_copy_semester_success, nameToken)
    val resolveCopyName: (CourseTable) -> String = { table ->
        copySemesterName(
            baseName = copyNameFormat.replace(nameToken, table.name),
            existingNames = uiState.courseTables.map { it.name }.toSet(),
            duplicatedName = { index ->
                copyNameIndexedFormat
                    .replace(nameToken, table.name)
                    .replace(indexToken, index.toString())
            }
        )
    }

    val openDeleteDialog: (CourseTable) -> Unit = { table ->
        coroutineScope.launch {
            val preview = viewModel.previewDeleteCourseTable(table)
            tableToDelete = table
            deletePreview = preview
            showDeleteConfirmDialog = true
        }
    }
    val viewAndNavigate: (CourseTable) -> Unit = { table ->
        val msg = toastSwitchFormat.replace("PLACEHOLDER", table.name)
        coroutineScope.launch {
            viewModel.switchCourseTableNow(table.id)
            ToastManager.show(msg)
            onNavigate(Destination.CourseSchedule)
        }
    }

    Scaffold(
        topBar = {
            AppTopAppBar(
                title = { Text(stringResource(Res.string.title_semester_management)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(vectorResource(Res.drawable.arrow_back_24px), contentDescription = a11yBack)
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = SettingsPageMaxWidth)
            ) {
                SemesterArchiveList(
                    uiState = uiState,
                    showAllGroups = showAllGroups,
                    onToggleShowAll = { showAllGroups = !showAllGroups },
                    onNewSemester = { showAddTableDialog = true },
                    onViewTimetable = { switchThen(null, Destination.CourseSchedule) },
                    onSemesterSettings = { switchThen(null, Destination.SemesterSettings) },
                    onRenameSemester = { table ->
                        editingTableInfo = table
                        editedTableName = table.name
                        showEditTableDialog = true
                    },
                    onSwitchSemester = { table -> viewModel.switchCourseTable(table.id) },
                    onViewSemester = viewAndNavigate,
                    onDeleteSemester = openDeleteDialog,
                    onCopySemester = { table ->
                        val newName = resolveCopyName(table)
                        val msg = copyToastFormat.replace(nameToken, newName)
                        coroutineScope.launch {
                            val copied = viewModel.duplicateSemester(table.id, newName)
                            ToastManager.show(if (copied) msg else toastCopyFailed)
                        }
                    },
                    onViewCouple = viewAndNavigate,
                    onDeleteCouple = openDeleteDialog,
                    onAddCouple = { selfTableId ->
                        coroutineScope.launch {
                            val created = viewModel.createCoupleTableForNow(selfTableId)
                            ToastManager.show(if (created) toastCoupleCreated else toastCoupleCreateFailed)
                        }
                    },
                    onImportSemester = { onNavigate(Destination.SchoolSelectionListScreen()) },
                    onRestoreBackup = { onNavigate(Destination.BackupAndRestore) }
                )
            }
        }

        if (showAddTableDialog) {
            AddCourseTableDialog(
                name = newTableName,
                onNameChange = { newTableName = it },
                onDismiss = {
                    showAddTableDialog = false
                    newTableName = ""
                },
                onConfirm = { addSuccessMsg ->
                    if (newTableName.isNotBlank()) {
                        val nameToCreate = newTableName
                        coroutineScope.launch {
                            val ok = viewModel.createNewCourseTableNow(nameToCreate)
                            ToastManager.show(if (ok) addSuccessMsg else toastCreateFailed)
                        }
                        showAddTableDialog = false
                        newTableName = ""
                    } else {
                        ToastManager.show(toastNameEmpty)
                    }
                }
            )
        }

        val tableBeingEdited = editingTableInfo
        if (showEditTableDialog && tableBeingEdited != null) {
            RenameCourseTableDialog(
                name = editedTableName,
                onNameChange = { editedTableName = it },
                onDismiss = {
                    showEditTableDialog = false
                    editingTableInfo = null
                    editedTableName = ""
                },
                onConfirm = {
                    if (editedTableName.isNotBlank()) {
                        val renamed = tableBeingEdited.copy(name = editedTableName)
                        coroutineScope.launch {
                            val ok = viewModel.updateCourseTableNow(renamed)
                            ToastManager.show(if (ok) toastEditSuccess else toastRenameFailed)
                        }
                        showEditTableDialog = false
                        editingTableInfo = null
                        editedTableName = ""
                    } else {
                        ToastManager.show(toastNameEmpty)
                    }
                }
            )
        }

        val targetToDelete = tableToDelete
        val currentPreview = deletePreview
        if (showDeleteConfirmDialog && targetToDelete != null && currentPreview != null) {
            DeleteCourseTableDialog(
                target = targetToDelete,
                preview = currentPreview,
                onDismiss = {
                    showDeleteConfirmDialog = false
                    tableToDelete = null
                    deletePreview = null
                },
                onConfirm = { deleteSuccessMsg ->
                    val expectedIds = currentPreview.targetIds
                    showDeleteConfirmDialog = false
                    tableToDelete = null
                    deletePreview = null
                    coroutineScope.launch {
                        when (viewModel.deleteCourseTableChecked(targetToDelete, expectedIds)) {
                            DeleteTableOutcome.Deleted -> ToastManager.show(deleteSuccessMsg)
                            DeleteTableOutcome.LastTableBlocked -> ToastManager.show(toastDeleteLastFailed)
                            DeleteTableOutcome.ScopeChanged -> {
                                ToastManager.show(toastDeleteScopeChanged)
                                val refreshed = viewModel.previewDeleteCourseTable(targetToDelete)
                                if (refreshed.tables.any { it.id == targetToDelete.id }) {
                                    tableToDelete = targetToDelete
                                    deletePreview = refreshed
                                    showDeleteConfirmDialog = true
                                }
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun AddCourseTableDialog(
    name: String,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (successMsg: String) -> Unit
) {
    val addSuccessMsg = stringResource(Res.string.toast_add_table_success, name)
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.dialog_title_add_table)) },
        text = {
            AppTextField(
                value = name,
                onValueChange = onNameChange,
                label = stringResource(Res.string.label_table_name),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            AppDialogActions(
                confirmText = stringResource(Res.string.action_add),
                onConfirm = { onConfirm(addSuccessMsg) },
                dismissText = stringResource(Res.string.action_cancel),
                onDismiss = onDismiss
            )
        },
        dismissButton = {}
    )
}

@Composable
private fun RenameCourseTableDialog(
    name: String,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.dialog_title_edit_table)) },
        text = {
            AppTextField(
                value = name,
                onValueChange = onNameChange,
                label = stringResource(Res.string.label_table_name),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            AppDialogActions(
                confirmText = stringResource(Res.string.a11y_save),
                onConfirm = onConfirm,
                dismissText = stringResource(Res.string.action_cancel),
                onDismiss = onDismiss
            )
        },
        dismissButton = {}
    )
}

@Composable
private fun DeleteCourseTableDialog(
    target: CourseTable,
    preview: DeleteTablePreview,
    onDismiss: () -> Unit,
    onConfirm: (successMsg: String) -> Unit
) {
    val partnerTable = preview.tables.firstOrNull { it.id != target.id }
    val confirmDeleteText = if (partnerTable != null) {
        stringResource(
            Res.string.dialog_text_confirm_delete_with_couple,
            target.name,
            partnerTable.name,
            preview.courseCount,
            preview.noteCount
        )
    } else {
        stringResource(
            Res.string.dialog_text_confirm_delete_with_counts,
            target.name,
            preview.courseCount,
            preview.noteCount
        )
    }
    val deleteSuccessMsg = stringResource(Res.string.toast_delete_table_success, target.name)

    AppDangerDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.confirm_delete),
        text = confirmDeleteText,
        confirmText = stringResource(Res.string.action_delete),
        onConfirm = { onConfirm(deleteSuccessMsg) },
        dismissText = stringResource(Res.string.action_cancel),
        onDismiss = onDismiss
    )
}

@Composable
private fun SemesterArchiveList(
    uiState: ManageCourseTablesUiState,
    showAllGroups: Boolean,
    onToggleShowAll: () -> Unit,
    onNewSemester: () -> Unit,
    onViewTimetable: () -> Unit,
    onSemesterSettings: () -> Unit,
    onRenameSemester: (CourseTable) -> Unit,
    onSwitchSemester: (CourseTable) -> Unit,
    onViewSemester: (CourseTable) -> Unit,
    onDeleteSemester: (CourseTable) -> Unit,
    onCopySemester: (CourseTable) -> Unit,
    onViewCouple: (CourseTable) -> Unit,
    onDeleteCouple: (CourseTable) -> Unit,
    onAddCouple: (String) -> Unit,
    onImportSemester: () -> Unit,
    onRestoreBackup: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = appSpacing().pageHorizontal),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(appSpacing().sectionGap)
    ) {
        item(key = "header") {
            SemesterArchiveHeader(
                totalCount = uiState.semesterCount,
                hasCurrent = uiState.currentSemester != null,
                onNewSemester = onNewSemester
            )
        }

        val currentSemester = uiState.currentSemester
        if (currentSemester != null) {
            item(key = "current-semester") {
                SemesterSwipeRow(
                    selfCard = {
                        val cardMotion = LocalAppMotion.current
                        AnimatedContent(
                            targetState = currentSemester,
                            transitionSpec = {
                                fadeIn(tween(cardMotion.tokens.statusFadeMs)) togetherWith
                                    fadeOut(tween(cardMotion.tokens.statusFadeMs))
                            },
                            label = "currentSemesterCard"
                        ) { semester ->
                            CurrentSemesterCard(
                                semester = semester,
                                currentWeek = uiState.currentWeek,
                                weekPercent = uiState.currentWeekPercent,
                                onViewTimetable = onViewTimetable,
                                onSemesterSettings = onSemesterSettings,
                                onRename = { onRenameSemester(semester.table) }
                            )
                        }
                    },
                    coupleCard = {
                        CoupleSwipePage(
                            couple = currentSemester.couple,
                            selfTableId = currentSemester.table.id,
                            onViewCouple = onViewCouple,
                            onDeleteCouple = onDeleteCouple,
                            onAddCouple = onAddCouple,
                            onRenameCouple = onRenameSemester
                        )
                    }
                )
            }
        } else {
            item(key = "empty-hint") {
                AppEmptyState(
                    hint = stringResource(Res.string.text_no_semesters_hint),
                    modifier = Modifier.fillMaxWidth(),
                    fillScreen = false
                )
            }
        }

        if (uiState.historyGroups.isNotEmpty()) {
            item(key = "history-section") {
                val visibleGroups = if (showAllGroups) uiState.historyGroups else uiState.historyGroups.take(2)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(appSpacing().cardGap)
                ) {
                    visibleGroups.forEach { group ->
                        HistoryYearGroup(
                            group = group,
                            onSwitch = onSwitchSemester,
                            onView = onViewSemester,
                            onRename = onRenameSemester,
                            onDelete = onDeleteSemester,
                            onCopy = onCopySemester,
                            onViewCouple = onViewCouple,
                            onDeleteCouple = onDeleteCouple,
                            onAddCouple = onAddCouple
                        )
                    }
                    if (uiState.historyGroups.size > 2) {
                        MoreSemestersButton(expanded = showAllGroups, onClick = onToggleShowAll)
                    }
                }
            }
        }

        item(key = "new-semester-actions") {
            NewSemesterActionsCard(
                onCreateManually = onNewSemester,
                onImport = onImportSemester,
                onRestoreBackup = onRestoreBackup
            )
        }
    }
}

@Composable
private fun SemesterArchiveHeader(
    totalCount: Int,
    hasCurrent: Boolean,
    onNewSemester: () -> Unit
) {
    val colors = appColors()
    val a11yNewSemester = stringResource(Res.string.a11y_new_semester)

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(Res.string.semester_archive_eyebrow),
            style = TextStyle(
                fontFamily = claudeReadingSerif(),
                fontSize = 11.sp,
                fontWeight = appType().titleWeight,
                letterSpacing = 0.1.em,
                lineHeight = 14.sp
            ),
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(Res.string.title_semester_management),
                style = MaterialTheme.typography.displaySmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.primary)
                    .clickable(onClick = onNewSemester),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = vectorResource(Res.drawable.add_24px),
                    contentDescription = a11yNewSemester,
                    tint = colors.textOnPrimary,
                    modifier = Modifier.size(appIconSize().small)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val countText = totalCount.toString()
            val totalText = stringResource(Res.string.total_tables_count_format, totalCount)
            val annotated = buildAnnotatedString {
                val idx = totalText.indexOf(countText)
                if (idx >= 0) {
                    append(totalText.substring(0, idx))
                    withStyle(
                        SpanStyle(fontWeight = appType().titleWeight, color = colors.textPrimary)
                    ) { append(countText) }
                    append(totalText.substring(idx + countText.length))
                } else {
                    append(totalText)
                }
            }
            Text(
                text = annotated,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Text(
                text = "·",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            if (hasCurrent) {
                SuccessStatusBadge(
                    text = stringResource(Res.string.status_current_semester),
                    icon = vectorResource(Res.drawable.schedule_24px)
                )
            }
        }
    }
}
