package com.shangkeschedule.ui.agenda

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.shangkeschedule.data.db.main.ScheduleCategory
import com.shangkeschedule.tool.TimeTextUtils
import com.shangkeschedule.ui.components.AppAlertDialog
import com.shangkeschedule.ui.components.AppDialogActions
import com.shangkeschedule.ui.components.AppGlassBottomSheet
import com.shangkeschedule.ui.components.AppSwitch
import com.shangkeschedule.ui.components.AppTextField
import com.shangkeschedule.ui.components.DatePickerModal
import com.shangkeschedule.ui.components.NativeNumberPicker
import com.shangkeschedule.ui.components.ToastManager
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import dev.chrisbanes.haze.HazeState
import kotlin.time.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.action_cancel
import shangkeschedule.shared.generated.resources.action_confirm
import shangkeschedule.shared.generated.resources.agenda_add_location
import shangkeschedule.shared.generated.resources.agenda_add_note
import shangkeschedule.shared.generated.resources.agenda_ai_coming_soon
import shangkeschedule.shared.generated.resources.agenda_ai_hint
import shangkeschedule.shared.generated.resources.agenda_all_day
import shangkeschedule.shared.generated.resources.agenda_create
import shangkeschedule.shared.generated.resources.agenda_day_title_format
import shangkeschedule.shared.generated.resources.agenda_end_label
import shangkeschedule.shared.generated.resources.agenda_new_title
import shangkeschedule.shared.generated.resources.agenda_start_label
import shangkeschedule.shared.generated.resources.agenda_title_hint
import shangkeschedule.shared.generated.resources.arrow_drop_down_24px
import shangkeschedule.shared.generated.resources.close_24px
import shangkeschedule.shared.generated.resources.edit_24px
import shangkeschedule.shared.generated.resources.list_alt_24px
import shangkeschedule.shared.generated.resources.location_on_24px
import shangkeschedule.shared.generated.resources.schedule_24px
import shangkeschedule.shared.generated.resources.week_days_full_names

private enum class DateTimeTarget { START, END }

/**
 * 新建日程底部弹窗：标题 / 分类 / 全天 / 起止时间 / 地点 / 备注。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AgendaCreateSheet(
    initialDate: LocalDate,
    hazeState: HazeState?,
    onDismiss: () -> Unit,
    onCreate: (
        date: LocalDate,
        title: String,
        category: ScheduleCategory,
        isAllDay: Boolean,
        startTime: String?,
        endTime: String?,
        location: String?,
        note: String?
    ) -> Unit
) {
    val tokens = appColors()
    val shapes = appShapes()
    val spacing = appSpacing()
    val type = appType()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val weekFullNames = stringArrayResource(Res.array.week_days_full_names)
    val aiComingSoonText = stringResource(Res.string.agenda_ai_coming_soon)

    val nowHour = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).hour }
    val defaultStartHour = (nowHour + 1).coerceIn(0, 23)
    val defaultEndHour = (defaultStartHour + 1).coerceAtMost(23)

    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ScheduleCategory.TODO) }
    var allDay by remember { mutableStateOf(category == ScheduleCategory.TODO) }
    var startDate by remember { mutableStateOf(initialDate) }
    var endDate by remember { mutableStateOf(initialDate) }
    var startTime by remember { mutableStateOf(hourText(defaultStartHour, defaultStartHour == 23)) }
    var endTime by remember { mutableStateOf(hourText(defaultEndHour, defaultEndHour == 23)) }
    var location by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var timePickerTarget by remember { mutableStateOf<DateTimeTarget?>(null) }
    var datePickerTarget by remember { mutableStateOf<DateTimeTarget?>(null) }

    AppGlassBottomSheet(
        hazeState = hazeState,
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = spacing.pageHorizontal)
                .padding(bottom = spacing.sectionGap)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.agenda_new_title),
                    fontSize = type.sectionTitle,
                    fontWeight = appType().emphasisWeight,
                    color = tokens.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = vectorResource(Res.drawable.close_24px),
                        contentDescription = stringResource(Res.string.action_cancel),
                        tint = tokens.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.chipSmall)
                    .background(tokens.inputBg)
                    .clickable { ToastManager.show(aiComingSoonText) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = vectorResource(Res.drawable.edit_24px),
                    contentDescription = null,
                    tint = tokens.primary,
                    modifier = Modifier.size(appIconSize().small)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(Res.string.agenda_ai_hint),
                    fontSize = type.body,
                    color = tokens.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = vectorResource(Res.drawable.arrow_drop_down_24px),
                    contentDescription = null,
                    tint = tokens.textSecondary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            AppTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = stringResource(Res.string.agenda_title_hint),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScheduleCategory.entries.forEach { item ->
                    AgendaCategoryChip(
                        category = item,
                        selected = item == category,
                        onClick = {
                            category = item
                            allDay = item == ScheduleCategory.TODO
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = tokens.divider)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = vectorResource(Res.drawable.schedule_24px),
                    contentDescription = null,
                    tint = tokens.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(Res.string.agenda_all_day),
                    fontSize = type.body,
                    color = tokens.textPrimary
                )
                Spacer(modifier = Modifier.weight(1f))
                AppSwitch(checked = allDay, onCheckedChange = { allDay = it })
            }

            Spacer(modifier = Modifier.height(6.dp))

            AgendaDateTimeRow(
                label = stringResource(Res.string.agenda_start_label),
                date = startDate,
                weekNames = weekFullNames,
                time = if (allDay) null else startTime,
                trailingText = null,
                onDateClick = { datePickerTarget = DateTimeTarget.START },
                onTimeClick = { timePickerTarget = DateTimeTarget.START }
            )
            AgendaDateTimeRow(
                label = stringResource(Res.string.agenda_end_label),
                date = endDate,
                weekNames = weekFullNames,
                time = if (allDay) null else endTime,
                trailingText = if (allDay) null else durationText(startTime, endTime),
                onDateClick = { datePickerTarget = DateTimeTarget.END },
                onTimeClick = { timePickerTarget = DateTimeTarget.END }
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = tokens.divider)
            Spacer(modifier = Modifier.height(14.dp))

            AppTextField(
                value = location,
                onValueChange = { location = it },
                placeholder = stringResource(Res.string.agenda_add_location),
                singleLine = true,
                leadingIcon = {
                    Icon(
                        imageVector = vectorResource(Res.drawable.location_on_24px),
                        contentDescription = null,
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            AppTextField(
                value = note,
                onValueChange = { note = it },
                placeholder = stringResource(Res.string.agenda_add_note),
                singleLine = false,
                minLines = 2,
                leadingIcon = {
                    Icon(
                        imageVector = vectorResource(Res.drawable.list_alt_24px),
                        contentDescription = null,
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(appSpacing().sectionGap))

            // 提交后锁死，关闭前的双击穿透只落一条
            var submitted by remember { mutableStateOf(false) }
            Button(
                onClick = {
                    if (!submitted) {
                        submitted = true
                        onCreate(
                            startDate,
                            title.trim(),
                            category,
                            allDay,
                            if (allDay) null else startTime,
                            if (allDay) null else endTime,
                            location.trim().takeIf { it.isNotBlank() },
                            note.trim().takeIf { it.isNotBlank() }
                        )
                    }
                },
                enabled = !submitted && title.isNotBlank() && (allDay || startTime < endTime),
                shape = shapes.chip,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primary,
                    contentColor = tokens.textOnPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = stringResource(Res.string.agenda_create),
                    fontSize = type.rowTitle,
                    fontWeight = appType().titleWeight
                )
            }
        }
    }

    timePickerTarget?.let { target ->
        AgendaTimePickerDialog(
            title = stringResource(
                if (target == DateTimeTarget.START) Res.string.agenda_start_label
                else Res.string.agenda_end_label
            ),
            initialTime = if (target == DateTimeTarget.START) startTime else endTime,
            onDismiss = { timePickerTarget = null },
            onConfirm = { value ->
                if (target == DateTimeTarget.START) startTime = value else endTime = value
            }
        )
    }

    datePickerTarget?.let { target ->
        DatePickerModal(
            onDateSelected = { millis ->
                if (millis != null) {
                    val date = Instant.fromEpochMilliseconds(millis)
                        .toLocalDateTime(TimeZone.UTC)
                        .date
                    if (target == DateTimeTarget.START) startDate = date else endDate = date
                }
            },
            onDismiss = { datePickerTarget = null }
        )
    }
}

@Composable
private fun AgendaCategoryChip(
    category: ScheduleCategory,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = appColors()
    val shapes = appShapes()
    val dotColor = categoryColor(category)
    val container = if (selected) tokens.primary else tokens.inputBg
    val contentColor = if (selected) tokens.textOnPrimary else tokens.textPrimary

    Row(
        modifier = Modifier
            .clip(shapes.capsule)
            .background(container)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (selected) tokens.textOnPrimary else dotColor)
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = categoryLabel(category.key),
            fontSize = appType().body,
            fontWeight = if (selected) appType().titleWeight else appType().bodyWeight,
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
private fun AgendaDateTimeRow(
    label: String,
    date: LocalDate,
    weekNames: List<String>,
    time: String?,
    trailingText: String?,
    onDateClick: () -> Unit,
    onTimeClick: () -> Unit
) {
    val tokens = appColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = appType().body,
            color = tokens.textSecondary,
            modifier = Modifier.width(48.dp)
        )
        Text(
            text = stringResource(
                Res.string.agenda_day_title_format,
                date.month.number,
                date.day,
                weekNames.getOrNull(date.dayOfWeek.isoDayNumber - 1).orEmpty()
            ),
            fontSize = appType().body,
            color = tokens.textPrimary,
            modifier = Modifier
                .clip(appShapes().chipSmall)
                .clickable { onDateClick() }
                .padding(horizontal = 6.dp, vertical = 6.dp)
        )
        Spacer(modifier = Modifier.weight(1f))
        var lastShownTime by remember { mutableStateOf<String?>(null) }
        if (time != null) lastShownTime = time
        val chipFadeMs = LocalAppMotion.current.tokens.statusFadeMs
        AnimatedVisibility(
            visible = time != null,
            enter = fadeIn(tween(chipFadeMs)) + expandHorizontally(),
            exit = fadeOut(tween(chipFadeMs)) + shrinkHorizontally()
        ) {
            Text(
                text = lastShownTime.orEmpty(),
                fontSize = appType().body,
                fontWeight = appType().titleWeight,
                color = tokens.textPrimary,
                modifier = Modifier
                    .clip(appShapes().chipSmall)
                    .clickable { onTimeClick() }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            )
        }
        if (trailingText != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailingText,
                fontSize = appType().hint,
                color = tokens.textSecondary
            )
        }
    }
}

@Composable
private fun AgendaTimePickerDialog(
    title: String,
    initialTime: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val parsedMinutes = TimeTextUtils.parseMinutesOfDayOrNull(initialTime)
    var hour by remember {
        mutableIntStateOf(((parsedMinutes ?: DEFAULT_PICKER_MINUTES) / 60).coerceIn(0, 23))
    }
    var minute by remember {
        mutableIntStateOf(((parsedMinutes ?: DEFAULT_PICKER_MINUTES) % 60).coerceIn(0, 59))
    }
    val hours = remember { (0..23).map { it.toString().padStart(2, '0') } }
    val minutes = remember { (0..59).map { it.toString().padStart(2, '0') } }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = appType().emphasisWeight
            )
        },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NativeNumberPicker(
                    values = hours,
                    selectedValue = hour.toString().padStart(2, '0'),
                    onValueChange = { hour = it.toInt() },
                    modifier = Modifier.weight(1f)
                )
                Text(":", style = MaterialTheme.typography.titleMedium)
                NativeNumberPicker(
                    values = minutes,
                    selectedValue = minute.toString().padStart(2, '0'),
                    onValueChange = { minute = it.toInt() },
                    modifier = Modifier.weight(1f)
                )
            }
        },
        confirmButton = {
            AppDialogActions(
                confirmText = stringResource(Res.string.action_confirm),
                onConfirm = {
                    onConfirm(
                        hour.toString().padStart(2, '0') + ":" + minute.toString().padStart(2, '0')
                    )
                    onDismiss()
                },
                dismissText = stringResource(Res.string.action_cancel),
                onDismiss = onDismiss
            )
        },
        dismissButton = {}
    )
}
