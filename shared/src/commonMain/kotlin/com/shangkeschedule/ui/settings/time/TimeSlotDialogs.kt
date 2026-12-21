package com.shangkeschedule.ui.settings.time

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.db.main.TimeSlotScheme
import com.shangkeschedule.data.time.daysInMonth
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.AppTextField
import com.shangkeschedule.ui.components.NativeNumberPicker
import com.shangkeschedule.ui.components.ToastManager
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appSpacing
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.action_cancel
import shangkeschedule.shared.generated.resources.action_clear_dates
import shangkeschedule.shared.generated.resources.action_new_scheme
import shangkeschedule.shared.generated.resources.action_save_changes
import shangkeschedule.shared.generated.resources.default_scheme_name
import shangkeschedule.shared.generated.resources.dialog_title_new_scheme
import shangkeschedule.shared.generated.resources.dialog_title_scheme_dates
import shangkeschedule.shared.generated.resources.hint_scheme_dates_cross_year
import shangkeschedule.shared.generated.resources.hint_scheme_name
import shangkeschedule.shared.generated.resources.label_day
import shangkeschedule.shared.generated.resources.label_end_month_day
import shangkeschedule.shared.generated.resources.label_month
import shangkeschedule.shared.generated.resources.label_scheme_name
import shangkeschedule.shared.generated.resources.label_start_month_day
import shangkeschedule.shared.generated.resources.toast_scheme_dates_incomplete

/** 新建作息方案弹窗。 */
@Composable
fun CreateSchemeDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    val dialogTitleNewScheme = stringResource(Res.string.dialog_title_new_scheme)
    val labelSchemeName = stringResource(Res.string.label_scheme_name)
    val hintSchemeName = stringResource(Res.string.hint_scheme_name)
    val actionCancel = stringResource(Res.string.action_cancel)
    val actionNewScheme = stringResource(Res.string.action_new_scheme)

    var name by remember { mutableStateOf("") }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitleNewScheme) },
        text = {
            AppTextField(
                value = name,
                onValueChange = { name = it },
                label = labelSchemeName,
                placeholder = hintSchemeName,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            AppDialogActions(
                confirmText = actionNewScheme,
                onConfirm = { onCreate(name) },
                dismissText = actionCancel,
                onDismiss = onDismiss
            )
        },
        dismissButton = {}
    )
}

/** 设置作息方案生效日期范围（月-日，支持跨年）的弹窗。 */
@Composable
fun SchemeDateRangeDialog(
    schemeId: String,
    currentMeta: TimeSlotScheme?,
    onDismiss: () -> Unit,
    onConfirm: (startMonthDay: String?, endMonthDay: String?) -> Unit
) {
    val dialogTitleSchemeDates = stringResource(Res.string.dialog_title_scheme_dates)
    val defaultSchemeName = stringResource(Res.string.default_scheme_name)
    val labelStartMonthDay = stringResource(Res.string.label_start_month_day)
    val labelEndMonthDay = stringResource(Res.string.label_end_month_day)
    val labelMonth = stringResource(Res.string.label_month)
    val labelDay = stringResource(Res.string.label_day)
    val actionCancel = stringResource(Res.string.action_cancel)
    val actionSaveChanges = stringResource(Res.string.action_save_changes)
    val actionClearDates = stringResource(Res.string.action_clear_dates)
    val toastIncomplete = stringResource(Res.string.toast_scheme_dates_incomplete)
    val hintCrossYear = stringResource(Res.string.hint_scheme_dates_cross_year)

    val schemeDisplayName = if (schemeId == TimeSlot.DEFAULT_SCHEME_ID) defaultSchemeName else schemeId

    val initialStart = currentMeta?.startMonthDay?.let(::parseMonthDayParts)
    val initialEnd = currentMeta?.endMonthDay?.let(::parseMonthDayParts)

    val initialStartMonth = initialStart?.first ?: 3
    val initialStartDay = (initialStart?.second ?: 1).coerceIn(1, daysInMonth(initialStartMonth).coerceAtLeast(1))
    val initialEndMonth = initialEnd?.first ?: 10
    val initialEndDay = (initialEnd?.second ?: 1).coerceIn(1, daysInMonth(initialEndMonth).coerceAtLeast(1))
    var startMonth by remember { mutableIntStateOf(initialStartMonth) }
    var startDay by remember { mutableIntStateOf(initialStartDay) }
    var endMonth by remember { mutableIntStateOf(initialEndMonth) }
    var endDay by remember { mutableIntStateOf(initialEndDay) }

    val staticMonths = remember { (1..12).map { formatTwoDigits(it) } }
    val startDays = remember(startMonth) { (1..daysInMonth(startMonth)).map { formatTwoDigits(it) } }
    val endDays = remember(endMonth) { (1..daysInMonth(endMonth)).map { formatTwoDigits(it) } }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitleSchemeDates) },
        text = {
            Column {
                Text(schemeDisplayName, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(appSpacing().listGap))
                DateRangePickerRow(
                    label = labelStartMonthDay,
                    month = startMonth,
                    day = startDay,
                    months = staticMonths,
                    days = startDays,
                    labelMonth = labelMonth,
                    labelDay = labelDay,
                    onMonthChange = { newMonth ->
                        startMonth = newMonth
                        if (startDay > daysInMonth(newMonth)) startDay = daysInMonth(newMonth)
                    },
                    onDayChange = { startDay = it }
                )
                Spacer(modifier = Modifier.height(appSpacing().cardGap))
                DateRangePickerRow(
                    label = labelEndMonthDay,
                    month = endMonth,
                    day = endDay,
                    months = staticMonths,
                    days = endDays,
                    labelMonth = labelMonth,
                    labelDay = labelDay,
                    onMonthChange = { newMonth ->
                        endMonth = newMonth
                        if (endDay > daysInMonth(newMonth)) endDay = daysInMonth(newMonth)
                    },
                    onDayChange = { endDay = it }
                )
                if (startMonth * 100 + startDay > endMonth * 100 + endDay) {
                    Text(
                        text = hintCrossYear,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = appSpacing().listGap)
                    )
                }
                TextButton(
                    onClick = { onConfirm(null, null) },
                    modifier = Modifier.padding(top = appSpacing().listGap)
                ) {
                    Text(actionClearDates, color = appColors().textSecondary)
                }
            }
        },
        confirmButton = {
            AppDialogActions(
                confirmText = actionSaveChanges,
                onConfirm = {
                    if (!isValidMonthDay(startMonth, startDay) || !isValidMonthDay(endMonth, endDay)) {
                        ToastManager.show(toastIncomplete)
                        return@AppDialogActions
                    }
                    onConfirm(
                        formatMonthDay(startMonth, startDay),
                        formatMonthDay(endMonth, endDay)
                    )
                },
                dismissText = actionCancel,
                onDismiss = onDismiss
            )
        },
        dismissButton = {}
    )
}

@Composable
private fun DateRangePickerRow(
    label: String,
    month: Int,
    day: Int,
    months: List<String>,
    days: List<String>,
    labelMonth: String,
    labelDay: String,
    onMonthChange: (Int) -> Unit,
    onDayChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(64.dp)
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f)
        ) {
            Text(labelMonth, style = MaterialTheme.typography.labelSmall)
            NativeNumberPicker(
                values = months,
                selectedValue = formatTwoDigits(month),
                onValueChange = { onMonthChange(it.toInt()) },
                modifier = Modifier.fillMaxWidth()
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f)
        ) {
            Text(labelDay, style = MaterialTheme.typography.labelSmall)
            NativeNumberPicker(
                values = days,
                selectedValue = formatTwoDigits(day),
                onValueChange = { onDayChange(it.toInt()) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun parseMonthDayParts(value: String): Pair<Int, Int> {
    val parts = value.split("-")
    val month = parts.getOrNull(0)?.toIntOrNull() ?: 3
    val day = parts.getOrNull(1)?.toIntOrNull() ?: 1
    return month to day
}

private fun isValidMonthDay(month: Int, day: Int): Boolean =
    month in 1..12 && day in 1..daysInMonth(month)

private fun formatMonthDay(month: Int, day: Int): String =
    "${formatTwoDigits(month)}-${formatTwoDigits(day)}"
