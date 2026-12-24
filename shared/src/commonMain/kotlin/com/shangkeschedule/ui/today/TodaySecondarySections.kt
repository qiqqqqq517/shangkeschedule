package com.shangkeschedule.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.shangkeschedule.data.db.main.ScheduleCategory
import com.shangkeschedule.data.db.main.ScheduleEvent
import com.shangkeschedule.data.db.main.TodoItem
import com.shangkeschedule.data.model.ScheduleGridStyle
import com.shangkeschedule.data.repository.GradeSummary
import com.shangkeschedule.ui.components.AppCheckboxIndicator
import com.shangkeschedule.ui.components.AppGlassBottomSheet
import com.shangkeschedule.ui.components.rememberAppHaptics
import com.shangkeschedule.ui.grade.formatNumber
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appCourseBlock
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import com.shangkeschedule.ui.theme.rememberStatusFadeAlpha
import com.shangkeschedule.ui.theme.softFeatherRim
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.agenda_category_activity
import shangkeschedule.shared.generated.resources.agenda_category_exam
import shangkeschedule.shared.generated.resources.agenda_category_homework
import shangkeschedule.shared.generated.resources.agenda_category_other
import shangkeschedule.shared.generated.resources.agenda_category_todo
import shangkeschedule.shared.generated.resources.agenda_count_format
import shangkeschedule.shared.generated.resources.chevron_right_24px
import shangkeschedule.shared.generated.resources.grade_today_card_empty
import shangkeschedule.shared.generated.resources.grade_today_card_summary
import shangkeschedule.shared.generated.resources.grade_today_card_title
import shangkeschedule.shared.generated.resources.grade_value_none
import shangkeschedule.shared.generated.resources.title_today_schedule
import shangkeschedule.shared.generated.resources.today_todos_section
import shangkeschedule.shared.generated.resources.todo_count_format

/** 明日预览卡片。 */
@Composable
internal fun TodayTomorrowCard(
    model: CourseDisplayModel,
    gridStyle: ScheduleGridStyle,
    isDark: Boolean,
    style: TodayCardStyle
) {
    val colors = appColors()
    val accent = todayAccentColor(
        model = model,
        gridStyle = gridStyle,
        isDark = isDark,
        palette = appCourseBlock().palette
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(appShapes().card)
            .background(colors.cardBg)
            .then(
                if (style.material == TodayCardMaterial.SOFT) Modifier.softFeatherRim(appShapes().card)
                else Modifier
            )
    ) {
        Box(
            modifier = Modifier
                .width(TodayTomorrowAccentWidth)
                .fillMaxHeight()
                .background(accent)
        )
        Column(modifier = Modifier.weight(1f).padding(14.dp)) {
            Text(
                text = model.course.name,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = appType().titleWeight,
                    lineHeight = 19.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = todayTimeRange(model),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 12.sp,
                        fontWeight = appType().captionWeight
                    ),
                    color = colors.textSecondary
                )
                if (!gridStyle.hideLocation && model.course.position.isNotBlank()) {
                    Text(
                        text = " · ",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        color = colors.divider
                    )
                    Text(
                        text = model.course.position,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontWeight = appType().captionWeight
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun todayEventsSectionLabel(events: List<ScheduleEvent>): String {
    if (events.isEmpty()) return stringResource(Res.string.title_today_schedule)
    return events.map { event ->
        stringResource(
            when (ScheduleCategory.fromKey(event.category)) {
                ScheduleCategory.TODO -> Res.string.agenda_category_todo
                ScheduleCategory.ACTIVITY -> Res.string.agenda_category_activity
                ScheduleCategory.EXAM -> Res.string.agenda_category_exam
                ScheduleCategory.HOMEWORK -> Res.string.agenda_category_homework
                ScheduleCategory.OTHER -> Res.string.agenda_category_other
            }
        )
    }.distinct().joinToString(separator = " · ")
}

@Composable
private fun EventTitleRow(event: ScheduleEvent, onToggleDone: (String, Boolean) -> Unit) {
    val colors = appColors()
    val isTodo = ScheduleCategory.fromKey(event.category) == ScheduleCategory.TODO
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (isTodo) {
            AppCheckboxIndicator(
                checked = event.done,
                modifier = Modifier.toggleable(
                    value = event.done,
                    role = Role.Checkbox,
                    onValueChange = { onToggleDone(event.id, it) }
                )
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = event.title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 14.sp,
                fontWeight = appType().titleWeight,
                lineHeight = 18.sp
            ),
            color = colors.textPrimary,
            textDecoration = if (event.done) TextDecoration.LineThrough else null,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** 今日日程事件区段。 */
@Composable
internal fun TodayEventsSection(
    events: List<ScheduleEvent>,
    onToggleDone: (String, Boolean) -> Unit,
    style: TodayCardStyle
) {
    Spacer(modifier = Modifier.height(appSpacing().sectionTitleGap))
    TodaySectionLabelRow(
        label = todayEventsSectionLabel(events),
        trailing = stringResource(Res.string.agenda_count_format, events.size.toString()),
        fillWidth = true,
        labelFont = style.sectionLabelFont
    )
    Spacer(modifier = Modifier.height(6.dp))
    events.forEachIndexed { index, event ->
        TodayEventRow(event = event, isLast = index == events.lastIndex, onToggleDone = onToggleDone, style = style)
        if (index < events.lastIndex) Spacer(modifier = Modifier.height(6.dp))
    }
    Spacer(modifier = Modifier.height(appSpacing().sectionTitleGap))
}

@Composable
private fun TodayEventRow(
    event: ScheduleEvent,
    isLast: Boolean,
    onToggleDone: (String, Boolean) -> Unit,
    style: TodayCardStyle
) {
    val colors = appColors()
    val categoryColor = when (ScheduleCategory.fromKey(event.category)) {
        ScheduleCategory.TODO -> if (style.semanticEventColors) colors.success else Color(0xFF4CAF50)
        ScheduleCategory.ACTIVITY -> if (style.semanticEventColors) colors.warning else Color(0xFFFF9800)
        ScheduleCategory.EXAM -> if (style.semanticEventColors) colors.danger else Color(0xFFF44336)
        ScheduleCategory.HOMEWORK -> if (style.semanticEventColors) colors.info else Color(0xFF2196F3)
        ScheduleCategory.OTHER -> colors.textSecondary
    }
    val metaLine = listOfNotNull(
        stringResource(when (ScheduleCategory.fromKey(event.category)) {
            ScheduleCategory.TODO -> Res.string.agenda_category_todo
            ScheduleCategory.ACTIVITY -> Res.string.agenda_category_activity
            ScheduleCategory.EXAM -> Res.string.agenda_category_exam
            ScheduleCategory.HOMEWORK -> Res.string.agenda_category_homework
            ScheduleCategory.OTHER -> Res.string.agenda_category_other
        }),
        event.location
    ).joinToString(" · ")

    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(appSpacing().cardGap)
    ) {
        if (!event.startTime.isNullOrBlank()) {
            Box(modifier = Modifier.width(56.dp).fillMaxHeight()) {
                if (!isLast) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 6.dp, y = 18.dp)
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(colors.divider)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 9.dp, y = 6.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(categoryColor)
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .alpha(rememberStatusFadeAlpha(event.done, 0.5f).value)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardBg)
                .then(
                    if (style.material == TodayCardMaterial.SOFT) Modifier.softFeatherRim(RoundedCornerShape(12.dp))
                    else Modifier
                )
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Column {
                EventTitleRow(event = event, onToggleDone = onToggleDone)
                if (metaLine.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = appType().captionWeight,
                            lineHeight = 14.sp
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                event.note?.takeIf { it.isNotBlank() }?.let { note ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = appType().captionWeight,
                            lineHeight = 14.sp
                        ),
                        color = colors.textSecondary.copy(alpha = 0.75f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** 今日页「成绩 / GPA」卡（v4.66.0）。 */
@Composable
internal fun TodayGradeCard(
    summary: GradeSummary,
    style: TodayCardStyle,
    onClick: () -> Unit
) {
    val colors = appColors()
    Spacer(modifier = Modifier.height(appSpacing().sectionTitleGap))
    TodaySectionLabelRow(
        label = stringResource(Res.string.grade_today_card_title),
        trailing = null,
        fillWidth = true,
        labelFont = style.sectionLabelFont
    )
    Spacer(modifier = Modifier.height(6.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .background(colors.cardBg)
            .then(
                if (style.material == TodayCardMaterial.SOFT) Modifier.softFeatherRim(RoundedCornerShape(12.dp))
                else Modifier
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (summary.courseCount == 0) {
                Text(
                    text = stringResource(Res.string.grade_today_card_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                val noneText = stringResource(Res.string.grade_value_none)
                Text(
                    text = stringResource(
                        Res.string.grade_today_card_summary,
                        summary.gpa?.let { formatNumber(it) } ?: noneText,
                        summary.averageScore?.let { formatNumber(it) } ?: noneText
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
            }
        }
        Icon(
            imageVector = vectorResource(Res.drawable.chevron_right_24px),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
    Spacer(modifier = Modifier.height(appSpacing().sectionTitleGap))
}

/** 今日自建待办区段（`todo_items`）。 */
@Composable
internal fun TodayTodosSection(
    todos: List<TodoItem>,
    onToggle: (String, Boolean) -> Unit,
    onEdit: (TodoItem) -> Unit,
    style: TodayCardStyle
) {
    Spacer(modifier = Modifier.height(appSpacing().sectionTitleGap))
    TodaySectionLabelRow(
        label = stringResource(Res.string.today_todos_section),
        trailing = stringResource(Res.string.todo_count_format, todos.size.toString()),
        fillWidth = true,
        labelFont = style.sectionLabelFont
    )
    Spacer(modifier = Modifier.height(6.dp))
    todos.forEachIndexed { index, todo ->
        TodayTodoRow(
            todo = todo,
            isLast = index == todos.lastIndex,
            onToggle = onToggle,
            onEdit = onEdit,
            style = style
        )
        if (index < todos.lastIndex) Spacer(modifier = Modifier.height(6.dp))
    }
    Spacer(modifier = Modifier.height(appSpacing().sectionTitleGap))
}

@Composable
private fun TodayTodoRow(
    todo: TodoItem,
    isLast: Boolean,
    onToggle: (String, Boolean) -> Unit,
    onEdit: (TodoItem) -> Unit,
    style: TodayCardStyle
) {
    val colors = appColors()
    val haptics = rememberAppHaptics()
    val todoAccent = if (style.semanticEventColors) colors.success else Color(0xFF4CAF50)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onEdit(todo) },
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!todo.time.isNullOrBlank()) {
            Box(modifier = Modifier.width(56.dp).fillMaxHeight()) {
                if (!isLast) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 6.dp, y = 18.dp)
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(colors.divider)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 9.dp, y = 6.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(todoAccent)
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .alpha(rememberStatusFadeAlpha(todo.done, 0.5f).value)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardBg)
                .then(
                    if (style.material == TodayCardMaterial.SOFT) Modifier.softFeatherRim(RoundedCornerShape(12.dp))
                    else Modifier
                )
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppCheckboxIndicator(
                        checked = todo.done,
                        modifier = Modifier.toggleable(
                            value = todo.done,
                            role = Role.Checkbox,
                            onValueChange = {
                                haptics.tick()
                                onToggle(todo.id, it)
                            }
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = todo.title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            fontWeight = appType().titleWeight,
                            lineHeight = 18.sp
                        ),
                        color = colors.textPrimary,
                        textDecoration = if (todo.done) TextDecoration.LineThrough else null,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                todo.time?.takeIf { it.isNotBlank() }?.let { time ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = time,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = appType().captionWeight,
                            lineHeight = 14.sp
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                todo.note?.takeIf { it.isNotBlank() }?.let { note ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = note,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = appType().captionWeight,
                            lineHeight = 14.sp
                        ),
                        color = colors.textSecondary.copy(alpha = 0.75f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** 辅助操作轻量按钮（最小触控区 48dp）。 */
@Composable
internal fun TodayGhostButton(text: String, onClick: () -> Unit) {
    val colors = appColors()
    Row(
        modifier = Modifier
            .clip(appShapes().chip)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = appSpacing().touchMin)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = appType().titleWeight
            ),
            color = colors.textPrimary
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = vectorResource(Res.drawable.chevron_right_24px),
            contentDescription = null,
            modifier = Modifier.size(appIconSize().small),
            tint = colors.textPrimary
        )
    }
}

/** 今日页课程详情弹层。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TodayCourseDetailSheet(
    model: CourseDisplayModel,
    gridStyle: ScheduleGridStyle,
    isDark: Boolean,
    now: LocalTime,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    style: TodayCardStyle,
    isTomorrow: Boolean = false
) {
    val colors = appColors()
    val isFinished = !isTomorrow && todayIsCourseFinished(model, now)
    val isCurrent = !isTomorrow && !isFinished && todayIsCourseOngoing(model, now)
    val statusText = stringResource(
        when {
            isTomorrow -> style.statusUpcoming
            isCurrent -> style.statusLive
            isFinished -> style.statusDone
            else -> style.statusUpcoming
        }
    )

    AppGlassBottomSheet(
        hazeState = null,
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 40.dp)
        ) {
            Text(
                text = statusText,
                style = TextStyle(
                    fontFamily = style.titleFont,
                    fontSize = 12.sp,
                    fontWeight = appType().titleWeight,
                    letterSpacing = 0.1.em
                ),
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = model.course.name,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 20.sp,
                    fontWeight = appType().titleWeight
                ),
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(appSpacing().cardGap))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(appShapes().chip)
                    .then(
                        if (style.material == TodayCardMaterial.SOFT) Modifier.softFeatherRim(appShapes().chip)
                        else Modifier
                    )
            ) {
                TodayDetailRow(label = stringResource(style.metaTime), value = todayTimeRange(model))
                HorizontalDivider(thickness = 1.dp, color = colors.divider)
                if (model.course.position.isNotBlank()) {
                    TodayDetailRow(label = stringResource(style.metaRoom), value = model.course.position)
                    HorizontalDivider(thickness = 1.dp, color = colors.divider)
                }
                if (model.course.teacher.isNotBlank()) {
                    TodayDetailRow(label = stringResource(style.metaTeacher), value = model.course.teacher)
                    HorizontalDivider(thickness = 1.dp, color = colors.divider)
                }
                model.course.credit?.takeIf { it.isNotBlank() }?.let { credit ->
                    TodayDetailRow(label = stringResource(style.metaCredit), value = credit)
                }
            }

            Spacer(modifier = Modifier.height(appSpacing().sectionGap))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(appShapes().chip)
                        .background(colors.inputBg)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(style.sheetClose),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.sp,
                            fontWeight = appType().titleWeight
                        ),
                        color = colors.textPrimary
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(appShapes().chip)
                        .background(colors.primary)
                        .clickable(onClick = onEdit),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(style.sheetEdit),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.sp,
                            fontWeight = appType().titleWeight
                        ),
                        color = colors.textOnPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayDetailRow(label: String, value: String) {
    val colors = appColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.cardBgElevated)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                fontWeight = appType().captionWeight
            ),
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 14.sp,
                fontWeight = appType().titleWeight
            ),
            color = colors.textPrimary,
            textAlign = TextAlign.End
        )
    }
}
