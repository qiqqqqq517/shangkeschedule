package com.shangkeschedule.ui.settings.notification

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import com.shangkeschedule.tool.runSuspendCatching
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.ui.components.AppDangerDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.DatePickerModal
import com.shangkeschedule.ui.components.DateRangePickerModal
import com.shangkeschedule.ui.components.ToastManager
import com.shangkeschedule.ui.components.toUtcLocalDate
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appShapes
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.action_add_date_range
import shangkeschedule.shared.generated.resources.action_add_single_date
import shangkeschedule.shared.generated.resources.action_cancel
import shangkeschedule.shared.generated.resources.action_close
import shangkeschedule.shared.generated.resources.action_confirm
import shangkeschedule.shared.generated.resources.add_24px
import shangkeschedule.shared.generated.resources.calendar_today_24px
import shangkeschedule.shared.generated.resources.close_24px
import shangkeschedule.shared.generated.resources.dialog_desc_manage_skipped_dates
import shangkeschedule.shared.generated.resources.dialog_text_clear_confirmation
import shangkeschedule.shared.generated.resources.dialog_title_add_date_range
import shangkeschedule.shared.generated.resources.dialog_title_clear_confirmation
import shangkeschedule.shared.generated.resources.dialog_title_manage_skipped_dates
import shangkeschedule.shared.generated.resources.skipped_dates_none
import shangkeschedule.shared.generated.resources.toast_clear_failed
import shangkeschedule.shared.generated.resources.toast_clear_success
import shangkeschedule.shared.generated.resources.toast_skip_date_added
import shangkeschedule.shared.generated.resources.toast_skip_date_removed
import shangkeschedule.shared.generated.resources.toast_skip_range_added
import shangkeschedule.shared.generated.resources.toast_skip_range_invalid

/**
 * 跨平台共享的通知设置弹窗派发器。
 * 承接全平台（Android / Desktop / iOS）共用的跳过日期清空与管理弹窗。
 */
@Composable
fun CommonNotificationDialogDispatcher(
    uiState: NotificationSettingsUiState,
    viewModel: NotificationSettingsViewModel
) {
    val coroutineScope = rememberCoroutineScope()

    when (uiState.activeDialog) {
        is NotificationDialogType.ClearConfirmation -> {
            val successMsg = stringResource(Res.string.toast_clear_success)

            AppDangerDialog(
                onDismissRequest = { viewModel.dismissDialog() },
                title = stringResource(Res.string.dialog_title_clear_confirmation),
                text = stringResource(Res.string.dialog_text_clear_confirmation),
                confirmText = stringResource(Res.string.action_confirm),
                onConfirm = {
                    viewModel.clearSkippedDates { result ->
                        result.fold(
                            onSuccess = { ToastManager.show(successMsg) },
                            onFailure = { e ->
                                coroutineScope.launch {
                                    runSuspendCatching {
                                        val errorMsg = getString(Res.string.toast_clear_failed, e.message ?: "")
                                        ToastManager.show(errorMsg)
                                    }
                                }
                            }
                        )
                    }
                    viewModel.dismissDialog()
                },
                dismissText = stringResource(Res.string.action_cancel),
                onDismiss = { viewModel.dismissDialog() }
            )
        }

        is NotificationDialogType.ManageSkippedDates -> {
            val rangeAddedMsg = stringResource(Res.string.toast_skip_range_added)
            val rangeInvalidMsg = stringResource(Res.string.toast_skip_range_invalid)

            ManageSkippedDatesDialog(
                dates = uiState.skippedDates,
                onAddDate = { date ->
                    viewModel.addSkippedDate(date)
                    coroutineScope.launch {
                        runSuspendCatching {
                            ToastManager.show(getString(Res.string.toast_skip_date_added, date.toString()))
                        }
                    }
                },
                onRemoveDate = { date ->
                    viewModel.removeSkippedDate(date)
                    coroutineScope.launch {
                        runSuspendCatching {
                            ToastManager.show(getString(Res.string.toast_skip_date_removed, date))
                        }
                    }
                },
                onAddRange = { start, end ->
                    viewModel.addSkippedDateRange(start, end) { ok ->
                        ToastManager.show(if (ok) rangeAddedMsg else rangeInvalidMsg)
                    }
                },
                onDismiss = { viewModel.dismissDialog() }
            )
        }

        else -> Unit
    }
}

/**
 * 「管理跳过日期」弹窗：放假 / 停课日期可逐条增删，也可按区间批量添加。
 *
 * 所有改动立即写入设置（不弹二次确认）；写入后由 DataStore Flow 传导到
 * 提醒排程、早八闹钟与小组件课表。
 */
@Composable
fun ManageSkippedDatesDialog(
    dates: Set<String>,
    onAddDate: (LocalDate) -> Unit,
    onRemoveDate: (String) -> Unit,
    onAddRange: (LocalDate, LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    var showSingleDatePicker by remember { mutableStateOf(false) }
    var showRangePicker by remember { mutableStateOf(false) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.dialog_title_manage_skipped_dates)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(Res.string.dialog_desc_manage_skipped_dates),
                    style = MaterialTheme.typography.bodySmall,
                    color = appColors().textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { showSingleDatePicker = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            vectorResource(Res.drawable.add_24px),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(Res.string.action_add_single_date))
                    }
                    OutlinedButton(
                        onClick = { showRangePicker = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            vectorResource(Res.drawable.calendar_today_24px),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(Res.string.action_add_date_range))
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (dates.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.skipped_dates_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = appColors().textSecondary
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(100.dp),
                        modifier = Modifier.heightIn(max = 300.dp)
                    ) {
                        items(dates.toList().sorted(), key = { it }) { date ->
                            Surface(
                                shape = appShapes().chipSmall,
                                color = appColors().primarySoft,
                                modifier = Modifier.padding(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clickable { onRemoveDate(date) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = date,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = appColors().primary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        vectorResource(Res.drawable.close_24px),
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = appColors().primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            AppDialogActions(
                confirmText = stringResource(Res.string.action_close),
                onConfirm = onDismiss
            )
        },
        dismissButton = {}
    )

    // 选择器渲染在弹窗之外，避免弹窗套弹窗
    if (showSingleDatePicker) {
        DatePickerModal(
            onDateSelected = { millis ->
                if (millis != null) {
                    onAddDate(millis.toUtcLocalDate())
                }
            },
            onDismiss = { showSingleDatePicker = false }
        )
    }
    if (showRangePicker) {
        DateRangePickerModal(
            title = stringResource(Res.string.dialog_title_add_date_range),
            onDismiss = { showRangePicker = false },
            onConfirm = { start, end ->
                showRangePicker = false
                onAddRange(start, end)
            }
        )
    }
}
