package com.shangkeschedule.ui.grade

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shangkeschedule.Destination
import com.shangkeschedule.WebPagePurpose
import com.shangkeschedule.data.db.main.Grade
import com.shangkeschedule.data.model.GpaScale
import com.shangkeschedule.ui.components.AppDangerDialog
import com.shangkeschedule.ui.components.AppEmptyState
import com.shangkeschedule.ui.components.AppFab
import com.shangkeschedule.ui.components.AppSectionHeader
import com.shangkeschedule.ui.components.AppSegmentedControl
import com.shangkeschedule.ui.components.AppTopAppBar
import com.shangkeschedule.ui.components.ToastManager
import com.shangkeschedule.ui.components.rememberAppHaptics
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
import shangkeschedule.shared.generated.resources.content_copy_24px
import shangkeschedule.shared.generated.resources.delete_24px
import shangkeschedule.shared.generated.resources.grade_action_add
import shangkeschedule.shared.generated.resources.grade_action_clear
import shangkeschedule.shared.generated.resources.grade_action_import
import shangkeschedule.shared.generated.resources.grade_action_paste
import shangkeschedule.shared.generated.resources.grade_cancel
import shangkeschedule.shared.generated.resources.grade_clear_message
import shangkeschedule.shared.generated.resources.grade_clear_title
import shangkeschedule.shared.generated.resources.grade_cleared
import shangkeschedule.shared.generated.resources.grade_delete
import shangkeschedule.shared.generated.resources.grade_delete_message
import shangkeschedule.shared.generated.resources.grade_delete_title
import shangkeschedule.shared.generated.resources.grade_deleted
import shangkeschedule.shared.generated.resources.grade_empty_desc
import shangkeschedule.shared.generated.resources.grade_link_study_subtitle
import shangkeschedule.shared.generated.resources.grade_link_study_subtitle_empty
import shangkeschedule.shared.generated.resources.grade_link_study_title
import shangkeschedule.shared.generated.resources.grade_page_title
import shangkeschedule.shared.generated.resources.grade_paste_imported
import shangkeschedule.shared.generated.resources.grade_point_source_converted
import shangkeschedule.shared.generated.resources.grade_point_source_mixed
import shangkeschedule.shared.generated.resources.grade_point_source_school
import shangkeschedule.shared.generated.resources.grade_saved
import shangkeschedule.shared.generated.resources.grade_scale_label
import shangkeschedule.shared.generated.resources.grade_scale_note
import shangkeschedule.shared.generated.resources.grade_semester_unknown
import shangkeschedule.shared.generated.resources.grade_summary_average
import shangkeschedule.shared.generated.resources.grade_summary_count
import shangkeschedule.shared.generated.resources.grade_summary_credits
import shangkeschedule.shared.generated.resources.grade_summary_failed_fmt
import shangkeschedule.shared.generated.resources.grade_summary_gpa
import shangkeschedule.shared.generated.resources.grade_value_none
import shangkeschedule.shared.generated.resources.item_more_options
import shangkeschedule.shared.generated.resources.more_vert_24px
import shangkeschedule.shared.generated.resources.school_24px
import shangkeschedule.shared.generated.resources.study_curriculum_summary

/**
 * 成绩 / GPA 二级页（v4.66.0 新增，对齐星链课表的成绩模块）。
 *
 * 三条录入通道，按「离线优先」排序：
 * 1. **手动添加**：不依赖任何外部系统；
 * 2. **粘贴导入**：把教务成绩页文本粘进来，本地解析成草稿，用户改完再入库（不联网）；
 * 3. **从教务导入**：走已有的学校选择 → 内嵌 WebView 流程，在成绩页识别表格。
 *
 * 绩点制（4.0 / 5.0）全局持久化，切换后本页所有绩点与汇总实时重算。
 * 行组件 / 数值格式化与编辑 / 粘贴对话框已拆入同包独立文件。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GradeScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    viewModel: GradeViewModel = koinViewModel()
) {
    val groups by viewModel.groupedGrades.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val scale by viewModel.gpaScale.collectAsStateWithLifecycle()
    // v4.76.18：培养方案完成度，用于成绩页 → 学业情况页的联动条
    val studyProgress by viewModel.studyProgress.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    val tokens = appColors()

    // 新增 / 编辑对话框的数据源（null = 不显示；isEditing 由 id 是否为 null 决定）
    var editingGrade by remember { mutableStateOf<Grade?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Grade?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    // v4.76.22：导入 / 粘贴 / 清空 收进顶栏右上角的「更多」菜单（原先是一张占满整宽的三行卡片）
    var menuExpanded by remember { mutableStateOf(false) }

    val noneText = stringResource(Res.string.grade_value_none)
    // 提示文案在 Compose 上下文里先取好（协程里不能调 stringResource）
    val savedText = stringResource(Res.string.grade_saved)
    val deletedText = stringResource(Res.string.grade_deleted)
    val clearedText = stringResource(Res.string.grade_cleared)

    Scaffold(
        topBar = {
            AppTopAppBar(
                title = { Text(text = stringResource(Res.string.grade_page_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.arrow_back_24px),
                            contentDescription = stringResource(Res.string.a11y_back)
                        )
                    }
                },
                // v4.76.22：导入 / 粘贴 / 清空 从页面中部的大卡片收进右上角菜单，
                // 让首屏直接看到成绩汇总与列表（原先这三行占了整整一屏宽度）。
                actions = {
                    GradeActionsMenu(
                        expanded = menuExpanded,
                        hasGrades = groups.isNotEmpty(),
                        onExpandedChange = { menuExpanded = it },
                        onImportFromSchool = {
                            haptics.tick()
                            onNavigate(Destination.SchoolSelectionListScreen(WebPagePurpose.GRADE))
                        },
                        onPasteImport = {
                            haptics.tick()
                            showPasteDialog = true
                        },
                        onClearAll = { showClearConfirm = true }
                    )
                }
            )
        },
        floatingActionButton = {
            AppFab(
                onClick = { showAddDialog = true },
                icon = vectorResource(Res.drawable.add_24px),
                contentDescription = stringResource(Res.string.grade_action_add)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                horizontal = appSpacing().pageHorizontal,
                vertical = appSpacing().cardGap
            ),
            verticalArrangement = Arrangement.spacedBy(appSpacing().listGap)
        ) {
            // 汇总卡：绩点 / 平均分 / 已修学分 / 门数 + 绩点制切换
            item(key = "grade-summary") {
                GradeSummaryCard(
                    gpaText = summary.gpa?.let { formatNumber(it) } ?: noneText,
                    averageText = summary.averageScore?.let { formatNumber(it) } ?: noneText,
                    creditsText = formatNumber(summary.totalCredits),
                    courseCount = summary.courseCount,
                    failedCount = summary.failedCount,
                    schoolPointCount = summary.schoolPointCount,
                    convertedPointCount = summary.convertedPointCount,
                    gpaConvertedOnly = summary.gpaConvertedOnly,
                    scale = scale,
                    onSelectScale = { selectedScale ->
                        haptics.tick()
                        coroutineScope.launch {
                            viewModel.setGpaScale(selectedScale)
                        }
                    }
                )
            }

            // ★ v4.76.19：培养方案完成度联动条（成绩页 ⇄ 学业情况页）——**常驻显示**。
            //
            // v4.76.18 初版把它设成「有要求或有清单才显示」，理由是「不给空数据用户添噪音」。
            // 实际效果相反：**恰恰是还没设置过的新用户看不到这个入口**，也就永远发现不了
            // 学业情况页；用户反馈「没看到从成绩页跳转到学业页的方式」即由此而来。
            // 导航入口属于**结构性可达性**，不该由数据状态决定显隐 —— 改为无条件渲染，
            // 无数据时副标题换成引导文案（而不是把整行藏掉）。
            item(key = "grade-study-link") {
                SectionCard {
                    SettingItem(
                        title = stringResource(Res.string.grade_link_study_title),
                        subtitle = if (studyProgress.hasAnyRequirement) {
                            stringResource(
                                Res.string.grade_link_study_subtitle,
                                formatNumber(studyProgress.totalEarnedCredits),
                                formatNumber(studyProgress.totalRequiredCredits)
                            )
                        } else {
                            // 未设学分要求：引导去学业页设置，而不是隐藏入口
                            stringResource(Res.string.grade_link_study_subtitle_empty)
                        },
                        onClick = { onNavigate(Destination.StudyProgress) }
                    )
                    // 有课程清单时补一行门数进度（共 / 已修 / 未修），与学业页同口径。
                    if (studyProgress.hasAnyCurriculum) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(
                                Res.string.study_curriculum_summary,
                                studyProgress.totalPlannedCourses,
                                studyProgress.totalPlannedCourses - studyProgress.totalPendingCourses,
                                studyProgress.totalPendingCourses
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // v4.76.22：录入通道（导入 / 粘贴 / 清空）已移到顶栏右上角的「更多」菜单，
            // 此处不再渲染整宽卡片 —— 首屏留给成绩汇总与列表。

            if (groups.isEmpty()) {
                item(key = "grade-empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillParentMaxHeight(0.5f)
                    ) {
                        AppEmptyState(
                            hint = stringResource(Res.string.grade_empty_desc),
                            fillScreen = true,
                            actionLabel = stringResource(Res.string.grade_action_add),
                            onAction = { showAddDialog = true }
                        )
                    }
                }
            }

            groups.forEach { group ->
                item(key = "grade-semester-${group.semester}") {
                    AppSectionHeader(
                        text = group.semester.ifBlank {
                            stringResource(Res.string.grade_semester_unknown)
                        }
                    )
                }
                items(group.grades, key = { it.id }) { grade ->
                    // 本校绩点优先：学校算出的数字不能拿本机换算表覆盖，否则又对不上了
                    val effective = viewModel.effectivePointOf(grade, scale)
                    GradeRow(
                        grade = grade,
                        pointText = effective.first?.let { formatNumber(it) },
                        pointFromSchool = effective.second,
                        failed = viewModel.isFailed(grade),
                        onClick = { editingGrade = grade }
                    )
                }
            }

            item(key = "grade-bottom-gap") {
                Spacer(modifier = Modifier.height(appSpacing().sectionGap))
            }
        }
    }

    // 新增 / 编辑对话框
    if (showAddDialog || editingGrade != null) {
        GradeEditDialog(
            initial = editingGrade,
            onDismiss = {
                showAddDialog = false
                editingGrade = null
            },
            onSave = { payload ->
                // 先把目标记录取出来：协程真正执行时 editingGrade 可能已被置空（对话框关闭）
                val target = editingGrade
                coroutineScope.launch {
                    if (target == null) {
                        viewModel.addGrade(
                            semester = payload.semester,
                            courseName = payload.courseName,
                            credit = payload.credit,
                            scoreText = payload.scoreText,
                            category = payload.category,
                            isRetake = payload.isRetake,
                            note = payload.note
                        )
                    } else {
                        viewModel.updateGrade(
                            target.copy(
                                semester = payload.semester,
                                courseName = payload.courseName,
                                credit = payload.credit,
                                scoreText = payload.scoreText,
                                category = payload.category,
                                isRetake = payload.isRetake,
                                note = payload.note
                            )
                        )
                    }
                    haptics.confirm()
                    ToastManager.show(savedText)
                    showAddDialog = false
                    editingGrade = null
                }
            },
            onDelete = { target ->
                editingGrade = null
                pendingDelete = target
            }
        )
    }

    // 粘贴导入对话框
    if (showPasteDialog) {
        GradePasteDialog(
            onDismiss = { showPasteDialog = false },
            onParse = { text -> viewModel.parsePastedGrades(text) },
            onImport = { semester, drafts ->
                coroutineScope.launch {
                    val items = viewModel.buildPastedGrades(semester, drafts)
                    viewModel.importGrades(items)
                    haptics.confirm()
                    // 带参数的文案用挂起版 getString（协程内可用）
                    ToastManager.show(getString(Res.string.grade_paste_imported, items.size))
                    showPasteDialog = false
                }
            }
        )
    }

    // 删除单条确认
    pendingDelete?.let { target ->
        AppDangerDialog(
            onDismissRequest = { pendingDelete = null },
            title = stringResource(Res.string.grade_delete_title),
            text = stringResource(Res.string.grade_delete_message, target.courseName),
            confirmText = stringResource(Res.string.grade_delete),
            onConfirm = {
                pendingDelete = null
                coroutineScope.launch {
                    viewModel.deleteGrade(target.id)
                    ToastManager.show(deletedText)
                }
            },
            dismissText = stringResource(Res.string.grade_cancel),
            onDismiss = { pendingDelete = null }
        )
    }

    // 清空全部确认
    if (showClearConfirm) {
        AppDangerDialog(
            onDismissRequest = { showClearConfirm = false },
            title = stringResource(Res.string.grade_clear_title),
            // 清空会连重修记录一起删，所以这里用「全部记录数」，不能用排除重修后的 summary.courseCount
            text = stringResource(Res.string.grade_clear_message, viewModel.grades.value.size),
            confirmText = stringResource(Res.string.grade_delete),
            onConfirm = {
                showClearConfirm = false
                coroutineScope.launch {
                    viewModel.deleteAllGrades()
                    ToastManager.show(clearedText)
                }
            },
            dismissText = stringResource(Res.string.grade_cancel),
            onDismiss = { showClearConfirm = false }
        )
    }
}

/** 顶栏右上角「更多」菜单（导入 / 粘贴 / 清空）。 */
@Composable
private fun GradeActionsMenu(
    expanded: Boolean,
    hasGrades: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onImportFromSchool: () -> Unit,
    onPasteImport: () -> Unit,
    onClearAll: () -> Unit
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
                text = { Text(stringResource(Res.string.grade_action_import)) },
                leadingIcon = {
                    Icon(
                        imageVector = vectorResource(Res.drawable.school_24px),
                        contentDescription = null
                    )
                },
                onClick = {
                    onExpandedChange(false)
                    onImportFromSchool()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.grade_action_paste)) },
                leadingIcon = {
                    Icon(
                        imageVector = vectorResource(Res.drawable.content_copy_24px),
                        contentDescription = null
                    )
                },
                onClick = {
                    onExpandedChange(false)
                    onPasteImport()
                }
            )
            if (hasGrades) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(Res.string.grade_action_clear),
                            color = tokens.danger
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = vectorResource(Res.drawable.delete_24px),
                            contentDescription = null,
                            tint = tokens.danger
                        )
                    },
                    onClick = {
                        onExpandedChange(false)
                        onClearAll()
                    }
                )
            }
        }
    }
}

/** 成绩汇总卡：四项核心指标、挂科提示、绩点制切换与口径说明。 */
@Composable
private fun GradeSummaryCard(
    gpaText: String,
    averageText: String,
    creditsText: String,
    courseCount: Int,
    failedCount: Int,
    schoolPointCount: Int,
    convertedPointCount: Int,
    gpaConvertedOnly: Boolean,
    scale: GpaScale,
    onSelectScale: (GpaScale) -> Unit
) {
    val tokens = appColors()
    SectionCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SummaryStat(
                label = stringResource(Res.string.grade_summary_gpa),
                value = gpaText,
                modifier = Modifier.weight(1f)
            )
            SummaryStat(
                label = stringResource(Res.string.grade_summary_average),
                value = averageText,
                modifier = Modifier.weight(1f)
            )
            SummaryStat(
                label = stringResource(Res.string.grade_summary_credits),
                value = creditsText,
                modifier = Modifier.weight(1f)
            )
            SummaryStat(
                label = stringResource(Res.string.grade_summary_count),
                value = courseCount.toString(),
                modifier = Modifier.weight(1f)
            )
        }
        // R40-12：`GradeSummary.failedCount` 此前被完整计算却**全仓无消费方**
        //（汇总卡只有 gpa / 平均分 / 已修学分 / 门数四项）。后果：成绩页有不及格课时
        // 只有行内徽章，需逐行滚动才能发现；而学业页同类数据有类别级「挂科 N 门」提示。
        // 这里补一条仅在存在不及格时才出现的提示行，不挤占四列汇总卡的布局。
        if (failedCount > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(
                    Res.string.grade_summary_failed_fmt,
                    failedCount
                ),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.danger,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(modifier = Modifier.height(appSpacing().sectionTitleGap))
        SectionDivider()
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(Res.string.grade_scale_label),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        AppSegmentedControl(
            options = GpaScale.entries.map { stringResource(it.labelRes) },
            selectedIndex = GpaScale.entries.indexOf(scale),
            onSelect = { index -> onSelectScale(GpaScale.entries[index]) }
        )
        Text(
            text = stringResource(Res.string.grade_scale_note),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            modifier = Modifier.padding(top = 8.dp)
        )
        // 绩点口径说明（v4.75.0）：混口径的数字拿去和学校对账一定对不上，
        // 因此这里明说这个加权绩点里有多少门取自教务、多少门是本机换算。
        val pointSourceText = when {
            schoolPointCount > 0 && convertedPointCount > 0 ->
                stringResource(
                    Res.string.grade_point_source_mixed,
                    schoolPointCount,
                    convertedPointCount
                )

            schoolPointCount > 0 ->
                stringResource(
                    Res.string.grade_point_source_school,
                    schoolPointCount
                )

            convertedPointCount > 0 ->
                stringResource(
                    Res.string.grade_point_source_converted,
                    convertedPointCount
                )

            else -> null
        }
        pointSourceText?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = if (gpaConvertedOnly) tokens.textSecondary else tokens.primary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}
