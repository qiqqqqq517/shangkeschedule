package com.shangkeschedule.ui.settings.time

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.repository.DEFAULT_TIME_SLOTS
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.ui.components.AppDangerDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.AppEmptyState
import com.shangkeschedule.ui.components.AppGlassBottomSheet
import com.shangkeschedule.ui.components.AppSectionHeader
import com.shangkeschedule.ui.components.AppTopAppBar
import com.shangkeschedule.ui.components.ToastManager
import com.shangkeschedule.ui.theme.SettingsPageMaxWidth
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appSpacing
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_add_time_slot
import shangkeschedule.shared.generated.resources.a11y_back
import shangkeschedule.shared.generated.resources.a11y_save_all_settings
import shangkeschedule.shared.generated.resources.action_discard_changes
import shangkeschedule.shared.generated.resources.action_save_and_continue
import shangkeschedule.shared.generated.resources.add_24px
import shangkeschedule.shared.generated.resources.arrow_back_24px
import shangkeschedule.shared.generated.resources.common_action_continue_editing
import shangkeschedule.shared.generated.resources.common_dialog_title_abandon_changes
import shangkeschedule.shared.generated.resources.confirm_delete
import shangkeschedule.shared.generated.resources.dialog_text_confirm_delete_scheme
import shangkeschedule.shared.generated.resources.dialog_title_confirm_delete_course
import shangkeschedule.shared.generated.resources.dialog_unsaved_before_action
import shangkeschedule.shared.generated.resources.save_24px
import shangkeschedule.shared.generated.resources.text_no_time_slots_hint
import shangkeschedule.shared.generated.resources.timeslot_editing_vs_active_hint
import shangkeschedule.shared.generated.resources.timeslot_pending_changes
import shangkeschedule.shared.generated.resources.title_time_slot_list
import shangkeschedule.shared.generated.resources.title_time_slot_management
import shangkeschedule.shared.generated.resources.toast_restored_default
import shangkeschedule.shared.generated.resources.toast_save_failed
import shangkeschedule.shared.generated.resources.toast_save_in_progress
import shangkeschedule.shared.generated.resources.toast_saved_with_pending_changes
import shangkeschedule.shared.generated.resources.toast_scheme_name_duplicate
import shangkeschedule.shared.generated.resources.toast_scheme_name_empty
import shangkeschedule.shared.generated.resources.toast_settings_saved
import shangkeschedule.shared.generated.resources.toast_slot_added_unsaved
import shangkeschedule.shared.generated.resources.toast_slot_modified_unsaved
import shangkeschedule.shared.generated.resources.toast_slot_removed_unsaved

/**
 * 时间段管理界面的 Compose UI。
 * 选择器/时长/条目/开关已拆至 `TimeSlotComponents.kt`，编辑面板在 `TimeSlotEditSheet.kt`，
 * 弹窗在 `TimeSlotDialogs.kt`。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeSlotManagementScreen(
    onBack: () -> Unit,
    targetCourseTableId: String? = null,
    timeSlotViewModel: TimeSlotViewModel = koinViewModel()
) {
    val uiState by timeSlotViewModel.timeSlotsUiState.collectAsStateWithLifecycle()
    val isSaving by timeSlotViewModel.isSaving.collectAsStateWithLifecycle()

    LaunchedEffect(targetCourseTableId) {
        timeSlotViewModel.initWithTargetTable(targetCourseTableId)
    }

    val localTimeSlots = remember {
        mutableStateListOf<TimeSlot>().apply { addAll(uiState.timeSlots.sortedBy { it.number }) }
    }
    var localDefaultClassDuration by remember { mutableIntStateOf(uiState.defaultClassDuration) }
    var localDefaultBreakDuration by remember { mutableIntStateOf(uiState.defaultBreakDuration) }

    var showExitConfirmDialog by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showCreateSchemeDialog by remember { mutableStateOf(false) }
    var showSchemeDatesDialog by remember { mutableStateOf(false) }
    var pendingDeleteSchemeId by remember { mutableStateOf<String?>(null) }
    var editingSchemeForDates by remember { mutableStateOf<String?>(null) }

    val titleTimeSlotManagement = stringResource(Res.string.title_time_slot_management)
    val a11yBack = stringResource(Res.string.a11y_back)
    val a11yAddTimeSlot = stringResource(Res.string.a11y_add_time_slot)
    val a11ySaveAllSettings = stringResource(Res.string.a11y_save_all_settings)
    val toastSettingsSaved = stringResource(Res.string.toast_settings_saved)
    val savingText = stringResource(Res.string.toast_save_in_progress)
    val saveFailedText = stringResource(Res.string.toast_save_failed)
    val pendingText = stringResource(Res.string.toast_saved_with_pending_changes)
    val toastSlotRemovedUnsaved = stringResource(Res.string.toast_slot_removed_unsaved)
    val textNoTimeSlotsHint = stringResource(Res.string.text_no_time_slots_hint)
    val toastSlotModifiedUnsaved = stringResource(Res.string.toast_slot_modified_unsaved)
    val toastSlotAddedUnsaved = stringResource(Res.string.toast_slot_added_unsaved)
    val toastSchemeNameEmpty = stringResource(Res.string.toast_scheme_name_empty)
    val toastSchemeNameDuplicate = stringResource(Res.string.toast_scheme_name_duplicate)

    LaunchedEffect(uiState.isDataLoaded, uiState.currentSchemeId) {
        if (uiState.isDataLoaded) {
            localTimeSlots.clear()
            localTimeSlots.addAll(uiState.timeSlots.sortedBy { it.number })
            localDefaultClassDuration = uiState.defaultClassDuration
            localDefaultBreakDuration = uiState.defaultBreakDuration
        }
    }

    fun requestAction(action: () -> Unit) {
        if (timeSlotViewModel.isSaving.value) { ToastManager.show(savingText); return }
        val hasChanged = timeSlotViewModel.hasUnsavedChanges(
            currentTimeSlots = localTimeSlots.toList(),
            currentClassDuration = localDefaultClassDuration,
            currentBreakDuration = localDefaultBreakDuration
        )
        if (hasChanged) {
            pendingAction = action
            showExitConfirmDialog = true
        } else {
            action()
        }
    }
    val handleBackPress = { requestAction(onBack) }

    fun saveDraft(afterSave: (() -> Unit)? = null) {
        val submitted = localTimeSlots.sortedBy { it.number }
        val submittedClass = localDefaultClassDuration
        val submittedBreak = localDefaultBreakDuration
        timeSlotViewModel.onSaveAllSettings(
            timeSlots = submitted,
            classDuration = submittedClass,
            breakDuration = submittedBreak,
            onSaved = { saved ->
                if (localTimeSlots.toList().sortedBy { it.number } == submitted &&
                    localDefaultClassDuration == submittedClass && localDefaultBreakDuration == submittedBreak
                ) {
                    localTimeSlots.clear()
                    localTimeSlots.addAll(saved)
                }
            },
            onSuccess = {
                val clean = !timeSlotViewModel.hasUnsavedChanges(localTimeSlots.toList(), localDefaultClassDuration, localDefaultBreakDuration)
                ToastManager.show(if (clean) toastSettingsSaved else pendingText)
                if (clean) {
                    showExitConfirmDialog = false
                    pendingAction = null
                    afterSave?.invoke()
                }
            },
            onError = { ToastManager.show(it) },
        )
    }

    val navEventState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = navEventState,
        isBackEnabled = true,
        onBackCompleted = { handleBackPress() }
    )

    var showEditBottomSheet by remember { mutableStateOf(false) }
    var editingTimeSlot by remember { mutableStateOf<TimeSlot?>(null) }
    val hazeState = rememberHazeState()

    Box(modifier = Modifier.fillMaxSize().hazeSource(hazeState)) {
        Scaffold(
            topBar = {
                AppTopAppBar(
                    title = { Text(titleTimeSlotManagement) },
                    navigationIcon = {
                        IconButton(onClick = handleBackPress) {
                            Icon(vectorResource(Res.drawable.arrow_back_24px), contentDescription = a11yBack)
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            editingTimeSlot = null
                            showEditBottomSheet = true
                        }) {
                            Icon(vectorResource(Res.drawable.add_24px), contentDescription = a11yAddTimeSlot)
                        }
                        IconButton(
                            onClick = { saveDraft() },
                            enabled = uiState.isDataLoaded && localTimeSlots.isNotEmpty() && !isSaving
                        ) {
                            Icon(vectorResource(Res.drawable.save_24px), contentDescription = a11ySaveAllSettings)
                        }
                    }
                )
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier.fillMaxSize().padding(paddingValues),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().widthIn(max = SettingsPageMaxWidth),
                    contentPadding = PaddingValues(
                        start = appSpacing().pageHorizontal,
                        end = appSpacing().pageHorizontal,
                        bottom = appSpacing().contentBottom
                    ),
                    verticalArrangement = Arrangement.spacedBy(appSpacing().listGap)
                ) {
                    item {
                        Spacer(modifier = Modifier.height(appSpacing().sectionTitleGap))
                        SchemeSelector(
                            currentSchemeId = uiState.currentSchemeId,
                            schemeIds = uiState.schemeIds,
                            schemeMetas = uiState.schemeMetas,
                            onSwitch = { schemeId ->
                                if (schemeId != uiState.currentSchemeId) requestAction {
                                    timeSlotViewModel.onSwitchScheme(schemeId, onError = { ToastManager.show(it) })
                                }
                            },
                            onCreate = { requestAction { showCreateSchemeDialog = true } },
                            onDelete = { schemeId ->
                                if (schemeId == uiState.currentSchemeId) requestAction { pendingDeleteSchemeId = schemeId }
                                else pendingDeleteSchemeId = schemeId
                            },
                            onEditDates = { schemeId ->
                                editingSchemeForDates = schemeId
                                showSchemeDatesDialog = true
                            }
                        )
                        Spacer(modifier = Modifier.height(appSpacing().cardGap))
                        AutoSwitchToggle(
                            enabled = uiState.autoSwitchScheme,
                            onToggle = { timeSlotViewModel.onToggleAutoSwitch(it, onError = { message -> ToastManager.show(message) }) }
                        )
                        Spacer(modifier = Modifier.height(appSpacing().cardGap))
                        DefaultDurationSettings(
                            defaultClassDuration = localDefaultClassDuration,
                            onClassDurationChange = { newValue -> localDefaultClassDuration = newValue },
                            defaultBreakDuration = localDefaultBreakDuration,
                            onBreakDurationChange = { newValue -> localDefaultBreakDuration = newValue }
                        )
                        if (isSaving || timeSlotViewModel.hasUnsavedChanges(localTimeSlots.toList(), localDefaultClassDuration, localDefaultBreakDuration)) {
                            Text(
                                text = if (isSaving) savingText else stringResource(Res.string.timeslot_pending_changes),
                                color = appColors().textSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = appSpacing().cardGap),
                            )
                        }
                        Spacer(modifier = Modifier.height(appSpacing().cardGap))
                        if (localTimeSlots.isEmpty()) {
                            AppEmptyState(hint = textNoTimeSlotsHint)
                        } else {
                            AppSectionHeader(stringResource(Res.string.title_time_slot_list))
                        }

                        val editingSchemeName = uiState.schemeMetas.firstOrNull { it.schemeId == uiState.currentSchemeId }?.schemeId
                        val effectiveSchemeName = uiState.effectiveSchemeId
                        if (effectiveSchemeName != null && editingSchemeName != null && effectiveSchemeName != editingSchemeName) {
                            Text(
                                text = stringResource(
                                    Res.string.timeslot_editing_vs_active_hint,
                                    editingSchemeName,
                                    effectiveSchemeName
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = appSpacing().pageHorizontal, vertical = appSpacing().sectionTitleGap / 2)
                            )
                        }
                    }

                    itemsIndexed(localTimeSlots, key = { _, slot -> "slot_${slot.number}" }) { _, timeSlot ->
                        TimeSlotItem(
                            timeSlot = timeSlot,
                            onEditClick = {
                                editingTimeSlot = timeSlot
                                showEditBottomSheet = true
                            },
                            onDeleteClick = {
                                localTimeSlots.removeAll { it.number == timeSlot.number }
                                val remainingSlots = localTimeSlots.sortedBy { it.number }
                                localTimeSlots.clear()
                                localTimeSlots.addAll(remainingSlots)
                                ToastManager.show(toastSlotRemovedUnsaved)
                            }
                        )
                    }

                    item {
                        val toastRestoredDefault = stringResource(Res.string.toast_restored_default)
                        Spacer(modifier = Modifier.height(12.dp))
                        RestoreDefaultButton(
                            onClick = {
                                localTimeSlots.clear()
                                localTimeSlots.addAll(
                                    DEFAULT_TIME_SLOTS.map {
                                        TimeSlot(
                                            number = it.number,
                                            startTime = it.startTime,
                                            endTime = it.endTime,
                                            courseTableId = ""
                                        )
                                    }
                                )
                                ToastManager.show(toastRestoredDefault)
                            }
                        )
                        Spacer(modifier = Modifier.height(appSpacing().sectionGap))
                    }
                }
            }

            if (showEditBottomSheet) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                val isEditing = editingTimeSlot != null
                val (initialStart, initialEnd) = calculateInitialTimes(
                    isEditing,
                    editingTimeSlot,
                    localTimeSlots,
                    localDefaultBreakDuration,
                    localDefaultClassDuration
                )

                AppGlassBottomSheet(
                    hazeState = hazeState,
                    onDismissRequest = {
                        showEditBottomSheet = false
                        editingTimeSlot = null
                    },
                    sheetState = sheetState
                ) {
                    TimeSlotEditContent(
                        existingTimeSlots = localTimeSlots.toList(),
                        initialNumber = editingTimeSlot?.number ?: (localTimeSlots.maxOfOrNull { it.number }?.plus(1) ?: 1),
                        initialStartTime = initialStart,
                        initialEndTime = initialEnd,
                        initialAlias = editingTimeSlot?.alias,
                        isEditing = isEditing,
                        onDismiss = {
                            showEditBottomSheet = false
                            editingTimeSlot = null
                        },
                        onConfirm = { number, startTime, endTime, alias ->
                            val newOrUpdatedSlot = editingTimeSlot?.copy(
                                number = number, startTime = startTime, endTime = endTime, alias = alias,
                            ) ?: TimeSlot(number, startTime, endTime, courseTableId = "", alias = alias, schemeId = uiState.currentSchemeId)

                            val updatedList = localTimeSlots.toMutableList()
                            if (isEditing) {
                                val targetIdx = updatedList.indexOfFirst { it.number == number }
                                if (targetIdx != -1) {
                                    updatedList[targetIdx] = newOrUpdatedSlot

                                    // 结束时间有变化时，后方节次整体顺延至 23:59 为止。
                                    val originalEnd = editingTimeSlot?.endTime
                                    if (originalEnd != endTime) {
                                        val breakMin = localDefaultBreakDuration.coerceAtLeast(0)
                                        val classMin = localDefaultClassDuration.coerceAtLeast(1)
                                        var lastEnd = parseLocalTimeSafely(endTime)
                                        for (i in targetIdx + 1 until updatedList.size) {
                                            val newStart = plusMinutesClamped(lastEnd, breakMin)
                                            val newEnd = plusMinutesClamped(newStart, classMin)
                                            updatedList[i] = updatedList[i].copy(
                                                startTime = formatTime(newStart),
                                                endTime = formatTime(newEnd)
                                            )
                                            lastEnd = newEnd
                                        }
                                    }

                                    ToastManager.show(toastSlotModifiedUnsaved)
                                }
                            } else {
                                updatedList.add(newOrUpdatedSlot)
                                ToastManager.show(toastSlotAddedUnsaved)
                            }

                            localTimeSlots.clear()
                            localTimeSlots.addAll(updatedList.sortedBy { it.number })
                            showEditBottomSheet = false
                            editingTimeSlot = null
                        }
                    )
                }
            }

            if (showExitConfirmDialog) {
                AppAlertDialog(
                    onDismissRequest = { if (!timeSlotViewModel.isSaving.value) { showExitConfirmDialog = false; pendingAction = null } },
                    title = { Text(text = stringResource(Res.string.common_dialog_title_abandon_changes)) },
                    text = { Text(text = stringResource(Res.string.dialog_unsaved_before_action)) },
                    confirmButton = {
                        Column {
                            AppDialogActions(
                                confirmText = stringResource(Res.string.action_save_and_continue),
                                onConfirm = { saveDraft(pendingAction) },
                                confirmEnabled = !isSaving && localTimeSlots.isNotEmpty(),
                                dismissText = stringResource(Res.string.common_action_continue_editing),
                                onDismiss = { if (!timeSlotViewModel.isSaving.value) { showExitConfirmDialog = false; pendingAction = null } },
                            )
                            TextButton(enabled = !isSaving, onClick = {
                                if (timeSlotViewModel.isSaving.value) return@TextButton
                                val action = pendingAction
                                pendingAction = null
                                showExitConfirmDialog = false
                                action?.invoke()
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(Res.string.action_discard_changes), color = appColors().danger)
                            }
                        }
                    },
                    dismissButton = {}
                )
            }

            if (pendingDeleteSchemeId != null) {
                AppDangerDialog(
                    onDismissRequest = { pendingDeleteSchemeId = null },
                    title = stringResource(Res.string.dialog_title_confirm_delete_course),
                    text = stringResource(
                        Res.string.dialog_text_confirm_delete_scheme,
                        pendingDeleteSchemeId ?: ""
                    ),
                    confirmText = stringResource(Res.string.confirm_delete),
                    onConfirm = {
                        val schemeId = pendingDeleteSchemeId
                        pendingDeleteSchemeId = null
                        if (schemeId != null) timeSlotViewModel.onDeleteScheme(schemeId, onError = { ToastManager.show(it) })
                    }
                )
            }

            if (showCreateSchemeDialog) {
                CreateSchemeDialog(
                    onDismiss = { showCreateSchemeDialog = false },
                    onCreate = { name ->
                        timeSlotViewModel.onCreateScheme(
                            name = name,
                            onSuccess = { showCreateSchemeDialog = false },
                            onError = { code ->
                                when (code) {
                                    "empty" -> ToastManager.show(toastSchemeNameEmpty)
                                    "duplicate" -> ToastManager.show(toastSchemeNameDuplicate)
                                    else -> ToastManager.show(saveFailedText)
                                }
                            }
                        )
                    }
                )
            }

            val editingSchemeId = editingSchemeForDates
            if (showSchemeDatesDialog && editingSchemeId != null) {
                val currentMeta = uiState.schemeMetas.firstOrNull { it.schemeId == editingSchemeId }
                SchemeDateRangeDialog(
                    schemeId = editingSchemeId,
                    currentMeta = currentMeta,
                    onDismiss = {
                        showSchemeDatesDialog = false
                        editingSchemeForDates = null
                    },
                    onConfirm = { startMonthDay, endMonthDay ->
                        timeSlotViewModel.onSaveSchemeDates(
                            editingSchemeId, startMonthDay, endMonthDay,
                            onSuccess = { showSchemeDatesDialog = false; editingSchemeForDates = null },
                            onError = { ToastManager.show(it) },
                        )
                    }
                )
            }
        }
    }
}
