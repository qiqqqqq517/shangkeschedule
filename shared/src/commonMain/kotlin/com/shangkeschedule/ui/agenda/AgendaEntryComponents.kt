package com.shangkeschedule.ui.agenda

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shangkeschedule.data.db.main.ScheduleCategory
import com.shangkeschedule.ui.components.AppCard
import com.shangkeschedule.ui.components.AppCheckboxIndicator
import com.shangkeschedule.ui.components.rememberAppHaptics
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appType
import com.shangkeschedule.ui.theme.rememberStatusFadeAlpha
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_agenda_add
import shangkeschedule.shared.generated.resources.add_24px
import shangkeschedule.shared.generated.resources.agenda_category_activity
import shangkeschedule.shared.generated.resources.agenda_category_course
import shangkeschedule.shared.generated.resources.agenda_category_exam
import shangkeschedule.shared.generated.resources.agenda_category_homework
import shangkeschedule.shared.generated.resources.agenda_category_other
import shangkeschedule.shared.generated.resources.agenda_category_todo
import shangkeschedule.shared.generated.resources.agenda_day_title_format
import shangkeschedule.shared.generated.resources.agenda_group_afternoon
import shangkeschedule.shared.generated.resources.agenda_group_allday
import shangkeschedule.shared.generated.resources.agenda_group_evening
import shangkeschedule.shared.generated.resources.agenda_group_morning
import shangkeschedule.shared.generated.resources.agenda_status_finished
import shangkeschedule.shared.generated.resources.agenda_status_ongoing
import shangkeschedule.shared.generated.resources.agenda_status_upcoming
import shangkeschedule.shared.generated.resources.agenda_teacher_prefix
import shangkeschedule.shared.generated.resources.agenda_today_badge
import shangkeschedule.shared.generated.resources.schedule_24px

private val TIME_COLUMN_WIDTH = 56.dp

/** 时间列与条目卡之间的时间轴列宽（与今日页 16dp 横向节奏对齐）。 */
private val TIMELINE_COLUMN_WIDTH = 16.dp

@Composable
internal fun AgendaDayHeader(
    state: AgendaUiState,
    weekFullNames: List<String>,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = appColors()
    val shapes = appShapes()

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (state.selectedDate == state.today) {
            Box(
                modifier = Modifier
                    .clip(shapes.capsule)
                    .background(tokens.primarySoft)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = stringResource(Res.string.agenda_today_badge),
                    fontSize = appType().caption,
                    fontWeight = appType().titleWeight,
                    color = tokens.primary
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = stringResource(
                Res.string.agenda_day_title_format,
                state.selectedDate.month.number,
                state.selectedDate.day,
                weekFullNames.getOrNull(state.selectedDate.dayOfWeek.isoDayNumber - 1).orEmpty()
            ),
            fontSize = 15.sp,
            fontWeight = appType().emphasisWeight,
            color = tokens.textPrimary
        )
        Spacer(modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier
                .size(36.dp)
                .clickable { onCreate() },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(tokens.primarySoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = vectorResource(Res.drawable.add_24px),
                    contentDescription = stringResource(Res.string.a11y_agenda_add),
                    tint = tokens.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
internal fun AgendaGroupHeader(group: Int, count: Int) {
    val tokens = appColors()
    val label = when (group) {
        GROUP_ALL_DAY -> stringResource(Res.string.agenda_group_allday)
        GROUP_MORNING -> stringResource(Res.string.agenda_group_morning)
        GROUP_AFTERNOON -> stringResource(Res.string.agenda_group_afternoon)
        else -> stringResource(Res.string.agenda_group_evening)
    }
    Row(
        modifier = Modifier
            .padding(top = 4.dp)
            .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = vectorResource(Res.drawable.schedule_24px),
            contentDescription = null,
            tint = tokens.textSecondary,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = appType().caption,
            fontWeight = appType().titleWeight,
            color = tokens.textSecondary
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = count.toString(),
            fontSize = appType().hint,
            fontWeight = appType().titleWeight,
            color = tokens.textSecondary,
            modifier = Modifier
                .clip(appShapes().capsule)
                .background(tokens.inputBg)
                .padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AgendaEntryRow(
    entry: AgendaEntry,
    selectedDate: LocalDate,
    today: LocalDate,
    nowMinutes: Int,
    onDelete: () -> Unit,
    onToggleDone: () -> Unit
) {
    val tokens = appColors()
    val entryAlpha = rememberStatusFadeAlpha(entry.done, 0.55f)
    val haptics = rememberAppHaptics()
    val status = entryStatus(entry, selectedDate, today, nowMinutes)
    val statusLabel = when (status) {
        STATUS_FINISHED -> stringResource(Res.string.agenda_status_finished)
        STATUS_ONGOING -> stringResource(Res.string.agenda_status_ongoing)
        else -> stringResource(Res.string.agenda_status_upcoming)
    }
    val statusColor = when (status) {
        STATUS_FINISHED -> tokens.textSecondary
        STATUS_ONGOING -> tokens.success
        else -> tokens.primary
    }
    val categoryLabel = if (entry.isCourse) {
        stringResource(Res.string.agenda_category_course)
    } else {
        categoryLabel(entry.categoryKey)
    }
    val metaLine = listOfNotNull(
        categoryLabel,
        entry.location,
        entry.teacher?.let { stringResource(Res.string.agenda_teacher_prefix, it) }
    ).joinToString(" · ")
    val canToggleDone = !entry.isCourse &&
        ScheduleCategory.fromKey(entry.categoryKey) == ScheduleCategory.TODO

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        Column(
            modifier = Modifier
                .width(TIME_COLUMN_WIDTH)
                .padding(top = 2.dp),
            horizontalAlignment = Alignment.End
        ) {
            if (!entry.startTime.isNullOrBlank()) {
                Text(
                    text = entry.startTime,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = appType().titleWeight,
                        lineHeight = 17.sp
                    ),
                    color = tokens.textPrimary
                )
            }
            if (!entry.isAllDay && !entry.endTime.isNullOrBlank()) {
                Text(
                    text = entry.endTime,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = appType().bodyWeight,
                        lineHeight = 16.sp
                    ),
                    color = tokens.textSecondary
                )
            }
        }

        Box(
            modifier = Modifier
                .width(TIMELINE_COLUMN_WIDTH)
                .fillMaxHeight()
                .drawBehind {
                    val centerX = size.width / 2f
                    val dotY = 10.dp.toPx()
                    drawLine(
                        color = tokens.divider,
                        start = Offset(centerX, 0f),
                        end = Offset(centerX, size.height),
                        strokeWidth = 1.5.dp.toPx()
                    )
                    drawCircle(
                        color = tokens.primary,
                        radius = 3.dp.toPx(),
                        center = Offset(centerX, dotY)
                    )
                }
        ) {}

        AppCard(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer { alpha = entryAlpha.value },
            shape = appShapes().heroCard,
            elevation = 1
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { if (canToggleDone) onToggleDone() },
                        onLongClick = {
                            if (!entry.isCourse) {
                                haptics.confirm()
                                onDelete()
                            }
                        }
                    )
                    .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp)
            ) {
                if (canToggleDone) {
                    AppCheckboxIndicator(
                        checked = entry.done,
                        modifier = Modifier
                            .align(Alignment.Top)
                            .toggleable(
                                value = entry.done,
                                role = Role.Checkbox,
                                onValueChange = { onToggleDone() }
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 16.sp,
                            fontWeight = appType().titleWeight,
                            lineHeight = 20.sp
                        ),
                        color = tokens.textPrimary,
                        textDecoration = if (entry.done) TextDecoration.LineThrough else null,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    // 两个副行槽位恒定占位，使同页每张卡高度一致
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = appType().captionWeight,
                            lineHeight = 16.sp
                        ),
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = entry.note.orEmpty(),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = appType().captionWeight,
                            lineHeight = 16.sp
                        ),
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!entry.done) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = statusLabel,
                        fontSize = appType().hint,
                        color = statusColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun categoryLabel(key: String?): String = when (ScheduleCategory.fromKey(key)) {
    ScheduleCategory.TODO -> stringResource(Res.string.agenda_category_todo)
    ScheduleCategory.ACTIVITY -> stringResource(Res.string.agenda_category_activity)
    ScheduleCategory.EXAM -> stringResource(Res.string.agenda_category_exam)
    ScheduleCategory.HOMEWORK -> stringResource(Res.string.agenda_category_homework)
    ScheduleCategory.OTHER -> stringResource(Res.string.agenda_category_other)
}

@Composable
internal fun categoryColor(category: ScheduleCategory): Color {
    val tokens = appColors()
    return when (category) {
        ScheduleCategory.TODO -> tokens.success
        ScheduleCategory.ACTIVITY -> tokens.warning
        ScheduleCategory.EXAM -> tokens.danger
        ScheduleCategory.HOMEWORK -> tokens.info
        ScheduleCategory.OTHER -> tokens.textSecondary
    }
}
