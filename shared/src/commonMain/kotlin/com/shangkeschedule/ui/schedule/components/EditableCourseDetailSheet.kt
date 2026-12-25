package com.shangkeschedule.ui.schedule.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.tool.TimeTextUtils
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.ui.components.AppDangerDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.AppGlassBottomSheet
import com.shangkeschedule.ui.components.ThemedLoadingIndicator
import com.shangkeschedule.ui.components.ToastManager
import com.shangkeschedule.ui.settings.course.AddEditCourseUiState
import com.shangkeschedule.ui.settings.course.AddEditCourseViewModel
import com.shangkeschedule.ui.settings.course.ColorPickerBottomSheet
import com.shangkeschedule.ui.settings.course.CourseScheme
import com.shangkeschedule.ui.settings.course.CourseTimePickerBottomSheet
import com.shangkeschedule.ui.settings.course.CustomTimeRangePickerBottomSheet
import com.shangkeschedule.ui.settings.course.DayPickerDialog
import com.shangkeschedule.ui.settings.course.UiEvent
import com.shangkeschedule.ui.settings.course.WeekSelectorBottomSheet
import com.shangkeschedule.ui.theme.LocalIsDarkTheme
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.action_cancel
import shangkeschedule.shared.generated.resources.action_save_changes
import shangkeschedule.shared.generated.resources.common_action_continue_editing
import shangkeschedule.shared.generated.resources.common_action_exit_without_save
import shangkeschedule.shared.generated.resources.common_dialog_msg_unsaved_changes
import shangkeschedule.shared.generated.resources.common_dialog_title_abandon_changes
import shangkeschedule.shared.generated.resources.confirm_delete
import shangkeschedule.shared.generated.resources.course_apply_common_attrs_all
import shangkeschedule.shared.generated.resources.course_apply_common_attrs_current
import shangkeschedule.shared.generated.resources.course_apply_common_attrs_message
import shangkeschedule.shared.generated.resources.course_apply_common_attrs_title
import shangkeschedule.shared.generated.resources.delete_24px
import shangkeschedule.shared.generated.resources.dialog_text_delete_occurrence
import shangkeschedule.shared.generated.resources.dialog_title_delete_occurrence
import shangkeschedule.shared.generated.resources.label_assessment_method
import shangkeschedule.shared.generated.resources.label_course_color
import shangkeschedule.shared.generated.resources.label_credit
import shangkeschedule.shared.generated.resources.label_custom_time
import shangkeschedule.shared.generated.resources.label_day_of_week
import shangkeschedule.shared.generated.resources.label_is_lab
import shangkeschedule.shared.generated.resources.label_remark
import shangkeschedule.shared.generated.resources.label_section_range_suffix
import shangkeschedule.shared.generated.resources.toast_name_empty
import shangkeschedule.shared.generated.resources.toast_save_in_progress
import shangkeschedule.shared.generated.resources.toast_save_success
import shangkeschedule.shared.generated.resources.toast_saved_with_pending_changes
import shangkeschedule.shared.generated.resources.toast_time_invalid
import shangkeschedule.shared.generated.resources.today_meta_room
import shangkeschedule.shared.generated.resources.today_meta_teacher
import shangkeschedule.shared.generated.resources.today_meta_time
import shangkeschedule.shared.generated.resources.today_meta_weeks
import shangkeschedule.shared.generated.resources.today_sheet_delete_occurrence
import shangkeschedule.shared.generated.resources.week_days_full_names

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditableCourseDetailContent(
    courseId: String,
    fallbackName: String,
    fallbackDay: Int,
    currentWeek: Int?,
    viewModel: AddEditCourseViewModel,
    onDismissRequest: () -> Unit,
    onSaved: () -> Unit,
    onDeleteOccurrence: (Int) -> Unit,
    onCancelEditing: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // 打开即回到数据库最新值（保存后新增方案会拿到新的 dbId，避免二次保存写入重复课程行）
    LaunchedEffect(courseId) { viewModel.reload(courseId) }

    val colors = appColors()
    val dayNames = stringArrayResource(Res.array.week_days_full_names)
    val sectionSuffix = stringResource(Res.string.label_section_range_suffix)
    val saveSuccessText = stringResource(Res.string.toast_save_success)
    val nameEmptyText = stringResource(Res.string.toast_name_empty)
    val timeInvalidText = stringResource(Res.string.toast_time_invalid)
    val savingText = stringResource(Res.string.toast_save_in_progress)
    val pendingText = stringResource(Res.string.toast_saved_with_pending_changes)

    var showExitConfirmDialog by remember { mutableStateOf(false) }
    var showApplyAttrsConfirmDialog by remember { mutableStateOf(false) }
    var activeSchemeId by remember { mutableStateOf<String?>(null) }
    var showWeekSelector by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDayPicker by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // 被点击的课程就是本弹层的编辑对象。故意不做「找不到就退回第一个方案」的兜底：
    // 那会在 id 不匹配时静默编辑另一门课，属于数据错改；数据已加载却找不到该课程时直接关闭弹层
    val scheme: CourseScheme? = uiState.schemes.find { it.id == courseId }

    LaunchedEffect(uiState.isDataLoaded, scheme) {
        if (uiState.isDataLoaded && scheme == null) onDismissRequest()
    }

    // 「只删本次」的可行周次（v4.63.0）：仅当该课程确实排在被展示这一周时才提供删除
    val occurrenceWeek = currentWeek?.takeIf { week -> scheme?.weeks?.contains(week) == true }
    var showDeleteOccurrenceConfirm by remember(courseId, occurrenceWeek) { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.uiEvent.collect { event ->
            when (event) {
                UiEvent.SaveSuccess -> {
                    if (viewModel.hasUnsavedChanges() || viewModel.uiState.value.isSaving) {
                        ToastManager.show(pendingText)
                    } else {
                        ToastManager.show(saveSuccessText)
                        onSaved()
                    }
                }
                UiEvent.SavedWithChanges -> ToastManager.show(pendingText)
                is UiEvent.SaveError -> ToastManager.show(event.message)
                // 本弹层的「只删本次」不经过该事件（直接调用课表页的仓储删除）；此处仅为兜底
                UiEvent.DeleteSuccess -> onSaved()
                UiEvent.Cancel -> onCancelEditing()
            }
        }
    }

    // 未保存时手势/遮罩关闭：M3 会先把面板收起再回调 onDismissRequest，回弹并弹出确认框
    LaunchedEffect(showExitConfirmDialog) {
        if (showExitConfirmDialog) sheetState.show()
    }

    val requestCancelEditing = {
        if (viewModel.uiState.value.isSaving) {
            ToastManager.show(savingText)
        } else if (uiState.isDataLoaded && viewModel.hasUnsavedChanges()) {
            showExitConfirmDialog = true
        } else {
            onCancelEditing()
        }
    }

    val requestSave = {
        when {
            uiState.name.isBlank() -> ToastManager.show(nameEmptyText)
            !areSchemesTimeValid(uiState.schemes) -> ToastManager.show(timeInvalidText)
            viewModel.needsBatchAttributeConfirmation() -> showApplyAttrsConfirmDialog = true
            else -> viewModel.onSave(applyCommonAttributesToAll = false)
        }
    }

    AppGlassBottomSheet(
        // 弹层内没有 hazeSource 背板，传 null 退化为实色面板，避免玻璃分支内层蒙层未裁剪到圆角
        hazeState = null,
        onDismissRequest = requestCancelEditing,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
        ) {
            EditableCourseDetailHeader(
                dayLabel = dayNames.getOrNull((scheme?.day ?: fallbackDay) - 1).orEmpty(),
                name = if (uiState.isDataLoaded) uiState.name else fallbackName,
                isDataLoaded = uiState.isDataLoaded,
                canDeleteOccurrence = occurrenceWeek != null,
                isSaving = uiState.isSaving,
                onNameChange = viewModel::onNameChange,
                onDeleteOccurrenceClick = { showDeleteOccurrenceConfirm = true }
            )
            Spacer(modifier = Modifier.height(appSpacing().cardGap))

            if (!uiState.isDataLoaded || scheme == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ThemedLoadingIndicator()
                }
            } else {
                EditableCourseDetailForm(
                    scheme = scheme,
                    uiState = uiState,
                    dayNames = dayNames,
                    sectionSuffix = sectionSuffix,
                    viewModel = viewModel,
                    onPickTime = {
                        activeSchemeId = scheme.id
                        showTimePicker = true
                    },
                    onPickWeeks = {
                        activeSchemeId = scheme.id
                        showWeekSelector = true
                    },
                    onPickColor = {
                        activeSchemeId = scheme.id
                        showColorPicker = true
                    },
                    onPickDay = {
                        activeSchemeId = scheme.id
                        showDayPicker = true
                    },
                    modifier = Modifier.weight(1f, fill = false)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = appSpacing().cardGap),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SheetActionButton(
                    text = stringResource(Res.string.action_cancel),
                    backgroundColor = colors.inputBg,
                    contentColor = colors.textPrimary,
                    onClick = requestCancelEditing,
                    modifier = Modifier.weight(1f)
                )
                SheetActionButton(
                    text = stringResource(Res.string.action_save_changes),
                    backgroundColor = colors.primary,
                    contentColor = colors.textOnPrimary,
                    onClick = requestSave,
                    enabled = uiState.isDataLoaded && !uiState.isSaving,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    val activeScheme = uiState.schemes.find { it.id == activeSchemeId }
    if (activeScheme != null) {
        EditableCourseDetailPickers(
            activeScheme = activeScheme,
            uiState = uiState,
            showWeekSelector = showWeekSelector,
            showColorPicker = showColorPicker,
            showTimePicker = showTimePicker,
            showDayPicker = showDayPicker,
            viewModel = viewModel,
            onDismissWeekSelector = { showWeekSelector = false },
            onDismissColorPicker = { showColorPicker = false },
            onDismissTimePicker = { showTimePicker = false },
            onDismissDayPicker = { showDayPicker = false }
        )
    }

    EditableCourseDetailDialogs(
        showApplyAttrsConfirmDialog = showApplyAttrsConfirmDialog,
        showExitConfirmDialog = showExitConfirmDialog,
        showDeleteOccurrenceConfirm = showDeleteOccurrenceConfirm,
        occurrenceWeek = occurrenceWeek,
        courseDisplayName = uiState.name.ifBlank { fallbackName },
        onDismissApplyAttrs = { showApplyAttrsConfirmDialog = false },
        onApplyAttrsConfirm = { applyAll ->
            showApplyAttrsConfirmDialog = false
            viewModel.onSave(applyCommonAttributesToAll = applyAll)
        },
        onDismissExitConfirm = { showExitConfirmDialog = false },
        onConfirmExit = {
            showExitConfirmDialog = false
            onCancelEditing()
        },
        onDismissDeleteOccurrence = { showDeleteOccurrenceConfirm = false },
        onConfirmDeleteOccurrence = { week ->
            showDeleteOccurrenceConfirm = false
            if (!viewModel.uiState.value.isSaving) onDeleteOccurrence(week)
        }
    )
}

@Composable
private fun EditableCourseDetailHeader(
    dayLabel: String,
    name: String,
    isDataLoaded: Boolean,
    canDeleteOccurrence: Boolean,
    isSaving: Boolean,
    onNameChange: (String) -> Unit,
    onDeleteOccurrenceClick: () -> Unit
) {
    val colors = appColors()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dayLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = appType().titleWeight,
                    letterSpacing = 0.1.em
                ),
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            BasicTextField(
                value = name,
                onValueChange = onNameChange,
                enabled = isDataLoaded,
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 20.sp,
                    fontWeight = appType().titleWeight,
                    color = colors.textPrimary
                ),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (canDeleteOccurrence) {
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.dangerSoft)
                    .clickable(enabled = !isSaving, onClick = onDeleteOccurrenceClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = vectorResource(Res.drawable.delete_24px),
                    contentDescription = stringResource(Res.string.today_sheet_delete_occurrence),
                    modifier = Modifier.size(appIconSize().small),
                    tint = colors.danger
                )
            }
        }
    }
}

@Composable
private fun EditableCourseDetailForm(
    scheme: CourseScheme,
    uiState: AddEditCourseUiState,
    dayNames: List<String>,
    sectionSuffix: String,
    viewModel: AddEditCourseViewModel,
    onPickTime: () -> Unit,
    onPickWeeks: () -> Unit,
    onPickColor: () -> Unit,
    onPickDay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = appColors()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(appShapes().chip)
                .border(0.5.dp, colors.divider, appShapes().chip)
        ) {
            DetailActionRow(
                label = stringResource(Res.string.today_meta_time),
                onClick = onPickTime
            ) {
                DetailValueText(text = formatCourseTimeLabel(scheme, uiState.timeSlots, dayNames, sectionSuffix))
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            EditableDetailRow(
                label = stringResource(Res.string.today_meta_room),
                value = scheme.position,
                onValueChange = { newValue ->
                    viewModel.updateScheme(scheme.id) { it.copy(position = newValue) }
                }
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            EditableDetailRow(
                label = stringResource(Res.string.today_meta_teacher),
                value = scheme.teacher,
                onValueChange = { newValue ->
                    viewModel.updateScheme(scheme.id) { it.copy(teacher = newValue) }
                }
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            DetailActionRow(
                label = stringResource(Res.string.today_meta_weeks),
                onClick = onPickWeeks
            ) {
                DetailValueText(text = formatWeeks(scheme.weeks.sorted()))
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            EditableDetailRow(
                label = stringResource(Res.string.label_credit),
                value = uiState.credit,
                onValueChange = viewModel::onCreditChange
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            EditableDetailRow(
                label = stringResource(Res.string.label_assessment_method),
                value = uiState.assessmentMethod,
                onValueChange = viewModel::onAssessmentMethodChange
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            DetailSwitchRow(
                label = stringResource(Res.string.label_is_lab),
                checked = uiState.isLab,
                onCheckedChange = viewModel::onIsLabChange
            )
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            EditableDetailRow(
                label = stringResource(Res.string.label_remark),
                value = scheme.remark,
                onValueChange = { newRemark ->
                    viewModel.onSchemeRemarkChange(scheme.id, newRemark)
                },
                singleLine = false,
                maxLines = 5
            )
            // 备注字数上限（与整页编辑同一 300 字约束）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.cardBgElevated)
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${scheme.remark.length} / 300",
                    modifier = Modifier.align(Alignment.CenterEnd),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            DetailActionRow(
                label = stringResource(Res.string.label_course_color),
                onClick = onPickColor
            ) {
                val colorPair = uiState.courseColorMaps.getOrNull(scheme.colorIndex)
                val previewColor = if (LocalIsDarkTheme.current) colorPair?.dark else colorPair?.light
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(previewColor ?: Color.Transparent)
                        .border(0.5.dp, colors.outline, CircleShape)
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            DetailSwitchRow(
                label = stringResource(Res.string.label_custom_time),
                checked = scheme.isCustomTime,
                onCheckedChange = { isCustom ->
                    viewModel.toggleCustomTime(scheme.id, isCustom)
                }
            )

            // 自定义时间模式下，星期单独成行（节次行已由时间选择器承担）
            if (scheme.isCustomTime) {
                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                DetailActionRow(
                    label = stringResource(Res.string.label_day_of_week),
                    onClick = onPickDay
                ) {
                    DetailValueText(text = dayNames.getOrNull(scheme.day - 1).orEmpty())
                }
            }
        }

        Spacer(modifier = Modifier.height(appSpacing().sectionGap))
    }
}

@Composable
private fun EditableCourseDetailPickers(
    activeScheme: CourseScheme,
    uiState: AddEditCourseUiState,
    showWeekSelector: Boolean,
    showColorPicker: Boolean,
    showTimePicker: Boolean,
    showDayPicker: Boolean,
    viewModel: AddEditCourseViewModel,
    onDismissWeekSelector: () -> Unit,
    onDismissColorPicker: () -> Unit,
    onDismissTimePicker: () -> Unit,
    onDismissDayPicker: () -> Unit
) {
    if (showWeekSelector) {
        WeekSelectorBottomSheet(
            totalWeeks = uiState.semesterTotalWeeks,
            selectedWeeks = activeScheme.weeks,
            onDismissRequest = onDismissWeekSelector,
            onConfirm = { weeks: Set<Int> ->
                viewModel.updateScheme(activeScheme.id) { it.copy(weeks = weeks) }
                onDismissWeekSelector()
            },
            hazeState = null
        )
    }
    if (showColorPicker) {
        ColorPickerBottomSheet(
            colorMaps = uiState.courseColorMaps,
            selectedIndex = activeScheme.colorIndex,
            onDismissRequest = onDismissColorPicker,
            onConfirm = { index: Int ->
                viewModel.updateScheme(activeScheme.id) { it.copy(colorIndex = index) }
                onDismissColorPicker()
            },
            hazeState = null
        )
    }
    if (showTimePicker) {
        if (activeScheme.isCustomTime) {
            CustomTimeRangePickerBottomSheet(
                initialStartTime = activeScheme.customStartTime.ifBlank { TimeTextUtils.DEFAULT_CUSTOM_START_TIME },
                initialEndTime = activeScheme.customEndTime.ifBlank { "09:45" },
                onDismissRequest = onDismissTimePicker,
                onTimeRangeSelected = { start, end ->
                    viewModel.updateScheme(activeScheme.id) {
                        it.copy(customStartTime = start, customEndTime = end)
                    }
                    onDismissTimePicker()
                },
                hazeState = null
            )
        } else {
            CourseTimePickerBottomSheet(
                selectedDay = activeScheme.day,
                onDaySelected = { d -> viewModel.updateScheme(activeScheme.id) { it.copy(day = d) } },
                startSection = activeScheme.startSection,
                onStartSectionChange = { s ->
                    viewModel.updateScheme(activeScheme.id) { it.copy(startSection = s) }
                },
                endSection = activeScheme.endSection,
                onEndSectionChange = { e ->
                    viewModel.updateScheme(activeScheme.id) { it.copy(endSection = e) }
                },
                timeSlots = uiState.timeSlots,
                onDismissRequest = onDismissTimePicker,
                hazeState = null
            )
        }
    }
    if (showDayPicker) {
        DayPickerDialog(
            selectedDay = activeScheme.day,
            onDismissRequest = onDismissDayPicker,
            onDaySelected = { newDay ->
                viewModel.updateScheme(activeScheme.id) { it.copy(day = newDay) }
                onDismissDayPicker()
            }
        )
    }
}

@Composable
private fun EditableCourseDetailDialogs(
    showApplyAttrsConfirmDialog: Boolean,
    showExitConfirmDialog: Boolean,
    showDeleteOccurrenceConfirm: Boolean,
    occurrenceWeek: Int?,
    courseDisplayName: String,
    onDismissApplyAttrs: () -> Unit,
    onApplyAttrsConfirm: (Boolean) -> Unit,
    onDismissExitConfirm: () -> Unit,
    onConfirmExit: () -> Unit,
    onDismissDeleteOccurrence: () -> Unit,
    onConfirmDeleteOccurrence: (Int) -> Unit
) {
    if (showApplyAttrsConfirmDialog) {
        AppAlertDialog(
            onDismissRequest = onDismissApplyAttrs,
            title = { Text(text = stringResource(Res.string.course_apply_common_attrs_title)) },
            text = { Text(text = stringResource(Res.string.course_apply_common_attrs_message)) },
            confirmButton = {
                AppDialogActions(
                    confirmText = stringResource(Res.string.course_apply_common_attrs_all),
                    onConfirm = { onApplyAttrsConfirm(true) },
                    dismissText = stringResource(Res.string.course_apply_common_attrs_current),
                    onDismiss = { onApplyAttrsConfirm(false) }
                )
            },
            dismissButton = {}
        )
    }

    if (showExitConfirmDialog) {
        AppAlertDialog(
            onDismissRequest = onDismissExitConfirm,
            title = { Text(text = stringResource(Res.string.common_dialog_title_abandon_changes)) },
            text = { Text(text = stringResource(Res.string.common_dialog_msg_unsaved_changes)) },
            confirmButton = {
                AppDialogActions(
                    confirmText = stringResource(Res.string.common_action_exit_without_save),
                    onConfirm = onConfirmExit,
                    dismissText = stringResource(Res.string.common_action_continue_editing),
                    onDismiss = onDismissExitConfirm,
                    danger = true
                )
            },
            dismissButton = {}
        )
    }

    if (showDeleteOccurrenceConfirm && occurrenceWeek != null) {
        AppDangerDialog(
            onDismissRequest = onDismissDeleteOccurrence,
            title = stringResource(Res.string.dialog_title_delete_occurrence),
            text = stringResource(
                Res.string.dialog_text_delete_occurrence,
                courseDisplayName,
                occurrenceWeek
            ),
            confirmText = stringResource(Res.string.confirm_delete),
            onConfirm = { onConfirmDeleteOccurrence(occurrenceWeek) },
            dismissText = stringResource(Res.string.action_cancel),
            onDismiss = onDismissDeleteOccurrence
        )
    }
}

private fun areSchemesTimeValid(schemes: List<CourseScheme>): Boolean =
    schemes.all { s ->
        if (s.isCustomTime) {
            s.customStartTime.isNotBlank() && s.customEndTime.isNotBlank() && s.customStartTime < s.customEndTime
        } else {
            s.startSection <= s.endSection
        }
    }

private fun formatCourseTimeLabel(
    scheme: CourseScheme,
    timeSlots: List<TimeSlot>,
    dayNames: List<String>,
    sectionSuffix: String
): String {
    if (scheme.isCustomTime) {
        return "${scheme.customStartTime.ifBlank { "00:00" }}-${scheme.customEndTime.ifBlank { "00:00" }}"
    }
    val startAlias = timeSlots.find { it.number == scheme.startSection }?.alias
        ?: scheme.startSection.toString()
    val endAlias = timeSlots.find { it.number == scheme.endSection }?.alias
        ?: scheme.endSection.toString()
    val day = dayNames.getOrNull(scheme.day - 1).orEmpty()
    val range = if (startAlias == endAlias) "$startAlias $sectionSuffix" else "$startAlias-$endAlias $sectionSuffix"
    return if (day.isBlank()) range else "$day $range"
}
