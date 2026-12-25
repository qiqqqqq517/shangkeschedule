package com.shangkeschedule.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shangkeschedule.Destination
import com.shangkeschedule.WebPagePurpose
import com.shangkeschedule.data.db.main.CurriculumCourse
import com.shangkeschedule.data.model.StudyCategoryProgress
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.AppTopAppBar
import com.shangkeschedule.ui.components.ToastManager
import com.shangkeschedule.ui.settings.SectionCard
import com.shangkeschedule.ui.settings.SectionDivider
import com.shangkeschedule.ui.settings.SettingItem
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appSpacing
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_back
import shangkeschedule.shared.generated.resources.add_24px
import shangkeschedule.shared.generated.resources.arrow_back_24px
import shangkeschedule.shared.generated.resources.delete_24px
import shangkeschedule.shared.generated.resources.edit_24px
import shangkeschedule.shared.generated.resources.grade_cancel
import shangkeschedule.shared.generated.resources.grade_saved
import shangkeschedule.shared.generated.resources.item_more_options
import shangkeschedule.shared.generated.resources.more_vert_24px
import shangkeschedule.shared.generated.resources.school_24px
import shangkeschedule.shared.generated.resources.study_category_add
import shangkeschedule.shared.generated.resources.study_category_add_hint
import shangkeschedule.shared.generated.resources.study_category_empty
import shangkeschedule.shared.generated.resources.study_category_section
import shangkeschedule.shared.generated.resources.study_curriculum_add
import shangkeschedule.shared.generated.resources.study_curriculum_clear
import shangkeschedule.shared.generated.resources.study_curriculum_cleared
import shangkeschedule.shared.generated.resources.study_curriculum_count
import shangkeschedule.shared.generated.resources.study_curriculum_empty
import shangkeschedule.shared.generated.resources.study_curriculum_paste
import shangkeschedule.shared.generated.resources.study_curriculum_paste_imported
import shangkeschedule.shared.generated.resources.study_curriculum_section
import shangkeschedule.shared.generated.resources.study_footnote
import shangkeschedule.shared.generated.resources.study_import_entry
import shangkeschedule.shared.generated.resources.study_pending_section
import shangkeschedule.shared.generated.resources.study_requirement_removed
import shangkeschedule.shared.generated.resources.title_study_progress

/**
 * 学业情况（培养方案完成度）。
 * 卡片组件与编辑/导入弹窗已拆入同包独立文件。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyProgressScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    viewModel: StudyProgressViewModel = koinViewModel()
) {
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val curriculum by viewModel.curriculum.collectAsStateWithLifecycle()
    val tokens = appColors()
    val coroutineScope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<StudyCategoryProgress?>(null) }
    var addingCourse by remember { mutableStateOf(false) }
    var editingCourse by remember { mutableStateOf<CurriculumCourse?>(null) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    val savedText = stringResource(Res.string.grade_saved)
    val removedText = stringResource(Res.string.study_requirement_removed)
    val clearedText = stringResource(Res.string.study_curriculum_cleared)

    Scaffold(
        topBar = {
            AppTopAppBar(
                title = { Text(text = stringResource(Res.string.title_study_progress)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.arrow_back_24px),
                            contentDescription = stringResource(Res.string.a11y_back)
                        )
                    }
                },
                actions = {
                    StudyProgressActionsMenu(
                        expanded = menuExpanded,
                        hasCurriculum = curriculum.isNotEmpty(),
                        onExpandedChange = { menuExpanded = it },
                        onImportFromSchool = {
                            onNavigate(Destination.SchoolSelectionListScreen(purpose = WebPagePurpose.STUDY))
                        },
                        onAddCourse = { addingCourse = true },
                        onPasteImport = { showPasteDialog = true },
                        onClearCurriculum = { showClearConfirm = true }
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(
                start = appSpacing().pageHorizontal,
                end = appSpacing().pageHorizontal,
                top = appSpacing().cardGap,
                bottom = appSpacing().contentBottom
            ),
            verticalArrangement = Arrangement.spacedBy(appSpacing().cardGap)
        ) {
            item(key = "study-overview") {
                StudyOverviewCard(
                    progress = progress,
                    onOpenGrades = { onNavigate(Destination.Grade) }
                )
            }
            item(key = "study-category-title") {
                Text(
                    text = stringResource(Res.string.study_category_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.textPrimary,
                    modifier = Modifier.padding(top = appSpacing().sectionTitleGap)
                )
            }
            item(key = "study-category-list") {
                SectionCard {
                    if (progress.categories.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.study_category_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                            modifier = Modifier.padding(vertical = appSpacing().cardGap)
                        )
                    } else {
                        progress.categories.forEachIndexed { index, category ->
                            if (index > 0) SectionDivider()
                            StudyCategoryRow(
                                item = category,
                                onClick = { editing = category }
                            )
                        }
                    }
                }
            }

            if (progress.hasAnyCurriculum) {
                item(key = "study-pending-title") {
                    Text(
                        text = stringResource(Res.string.study_pending_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.textPrimary,
                        modifier = Modifier.padding(top = appSpacing().sectionTitleGap)
                    )
                }
                item(key = "study-pending-list") {
                    PendingCoursesCard(progress = progress)
                }
            }

            item(key = "study-category-add") {
                SettingItem(
                    title = stringResource(Res.string.study_category_add),
                    subtitle = stringResource(Res.string.study_category_add_hint),
                    leadingIcon = vectorResource(Res.drawable.add_24px),
                    onClick = { adding = true }
                )
            }

            item(key = "study-curriculum-title") {
                Text(
                    text = stringResource(Res.string.study_curriculum_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.textPrimary,
                    modifier = Modifier.padding(top = appSpacing().sectionTitleGap)
                )
            }
            item(key = "study-curriculum-manage") {
                SectionCard {
                    if (curriculum.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.study_curriculum_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                            modifier = Modifier.padding(vertical = appSpacing().cardGap)
                        )
                    } else {
                        Text(
                            text = stringResource(Res.string.study_curriculum_count, curriculum.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                }
            }
            if (curriculum.isNotEmpty()) {
                item(key = "study-curriculum-list") {
                    SectionCard {
                        curriculum.forEachIndexed { index, course ->
                            if (index > 0) SectionDivider()
                            CurriculumCourseRow(
                                item = course,
                                onClick = { editingCourse = course }
                            )
                        }
                    }
                }
            }

            item(key = "study-footnote") {
                Text(
                    text = stringResource(Res.string.study_footnote),
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary
                )
            }
        }
    }

    val editingItem = editing
    if (adding || editingItem != null) {
        StudyRequirementDialog(
            initial = editingItem,
            knownCategories = progress.categories
                .filter { it.courseCount > 0 && it.category.isNotBlank() }
                .map { it.category.trim() },
            onDismiss = {
                adding = false
                editing = null
            },
            onConfirm = { category, credits, requiredCourses, displayName ->
                viewModel.upsertRequirement(category, credits, requiredCourses, displayName)
                adding = false
                editing = null
                ToastManager.show(savedText)
            },
            onDelete = editingItem?.let { item ->
                {
                    viewModel.removeRequirement(item.category)
                    editing = null
                    ToastManager.show(removedText)
                }
            }
        )
    }

    if (addingCourse || editingCourse != null) {
        CurriculumCourseDialog(
            initial = editingCourse,
            knownCategories = progress.categories.map { it.category }.filter { it.isNotBlank() },
            onDismiss = {
                addingCourse = false
                editingCourse = null
            },
            onConfirm = { name, category, credit, term ->
                val target = editingCourse
                if (target == null) {
                    viewModel.addCurriculumCourse(name, category, credit, term)
                } else {
                    viewModel.updateCurriculumCourse(
                        target.copy(
                            courseName = name,
                            category = category,
                            credit = credit,
                            suggestedTerm = term
                        )
                    )
                }
                addingCourse = false
                editingCourse = null
                ToastManager.show(savedText)
            },
            onDelete = editingCourse?.let { item ->
                {
                    viewModel.deleteCurriculumCourse(item.id)
                    editingCourse = null
                    ToastManager.show(removedText)
                }
            }
        )
    }

    if (showPasteDialog) {
        CurriculumPasteDialog(
            onDismiss = { showPasteDialog = false },
            onParse = { text -> viewModel.parsePastedCurriculum(text) },
            onImport = { parsed ->
                coroutineScope.launch {
                    val (requirementCount, courseCount) = viewModel.importParsedCurriculum(parsed)
                    ToastManager.show(
                        getString(
                            Res.string.study_curriculum_paste_imported,
                            requirementCount,
                            courseCount
                        )
                    )
                    showPasteDialog = false
                }
            }
        )
    }

    if (showClearConfirm) {
        AppAlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(text = stringResource(Res.string.study_curriculum_clear)) },
            text = { Text(text = stringResource(Res.string.study_curriculum_empty)) },
            confirmButton = {
                AppDialogActions(
                    confirmText = stringResource(Res.string.study_curriculum_clear),
                    onConfirm = {
                        viewModel.deleteAllCurriculumCourses()
                        showClearConfirm = false
                        ToastManager.show(clearedText)
                    },
                    dismissText = stringResource(Res.string.grade_cancel),
                    onDismiss = { showClearConfirm = false }
                )
            }
        )
    }
}

@Composable
private fun StudyProgressActionsMenu(
    expanded: Boolean,
    hasCurriculum: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onImportFromSchool: () -> Unit,
    onAddCourse: () -> Unit,
    onPasteImport: () -> Unit,
    onClearCurriculum: () -> Unit
) {
    val tokens = appColors()
    Box {
        IconButton(onClick = { onExpandedChange(true) }) {
            Icon(
                imageVector = vectorResource(Res.drawable.more_vert_24px),
                contentDescription = stringResource(Res.string.item_more_options),
                tint = tokens.textSecondary,
                modifier = Modifier.size(appIconSize().large)
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) }
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.study_import_entry)) },
                leadingIcon = { Icon(vectorResource(Res.drawable.school_24px), contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onImportFromSchool()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.study_curriculum_add)) },
                leadingIcon = { Icon(vectorResource(Res.drawable.add_24px), contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onAddCourse()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.study_curriculum_paste)) },
                leadingIcon = { Icon(vectorResource(Res.drawable.edit_24px), contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onPasteImport()
                }
            )
            if (hasCurriculum) {
                DropdownMenuItem(
                    text = { Text(text = stringResource(Res.string.study_curriculum_clear), color = tokens.danger) },
                    leadingIcon = {
                        Icon(
                            imageVector = vectorResource(Res.drawable.delete_24px),
                            contentDescription = null,
                            tint = tokens.danger
                        )
                    },
                    onClick = {
                        onExpandedChange(false)
                        onClearCurriculum()
                    }
                )
            }
        }
    }
}
