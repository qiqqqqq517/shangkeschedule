package com.shangkeschedule.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.shangkeschedule.data.model.ScheduleGridStyle
import com.shangkeschedule.ui.components.AppGlassBottomSheet
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import com.shangkeschedule.ui.theme.mistFeatherRim
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.stringResource

/** 今日页课程详情弹层（自 TodaySecondarySections 独立拆分，保持单文件函数精简）。 */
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
    val timeSummary = if (!model.course.isCustomTime && model.course.startSection != null) {
        "${todayTimeRange(model)} · ${stringResource(style.sectionsFormat, todaySectionCount(model).toString())}"
    } else {
        todayTimeRange(model)
    }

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
            TodayDetailStatusBadge(
                isTomorrow = isTomorrow,
                isCurrent = isCurrent,
                isFinished = isFinished,
                style = style
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = model.course.name,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 20.sp,
                    fontWeight = appType().titleWeight,
                    lineBreak = LineBreak.Heading
                ),
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(appSpacing().cardGap))
            TodayCourseDetailMetaBlock(model = model, timeSummary = timeSummary, style = style)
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
private fun TodayDetailStatusBadge(
    isTomorrow: Boolean,
    isCurrent: Boolean,
    isFinished: Boolean,
    style: TodayCardStyle
) {
    val colors = appColors()
    val statusRes = when {
        isTomorrow -> style.statusUpcoming
        isCurrent -> style.statusLive
        isFinished -> style.statusDone
        else -> style.statusUpcoming
    }
    val (bg, fg) = when {
        isTomorrow -> colors.primarySoft to colors.primary
        isCurrent -> colors.successSoft to colors.success
        isFinished -> colors.inputBg to colors.textSecondary
        else -> colors.primarySoft to colors.primary
    }
    Box(
        modifier = Modifier
            .clip(appShapes().capsule)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = stringResource(statusRes),
            style = TextStyle(
                fontFamily = style.titleFont,
                fontSize = 12.sp,
                fontWeight = appType().titleWeight,
                letterSpacing = 0.04.em
            ),
            color = fg
        )
    }
}

@Composable
private fun TodayCourseDetailMetaBlock(
    model: CourseDisplayModel,
    timeSummary: String,
    style: TodayCardStyle
) {
    val colors = appColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(appShapes().chip)
            .then(
                if (style.material == TodayCardMaterial.SOFT) Modifier.mistFeatherRim(appShapes().chip)
                else Modifier
            )
    ) {
        TodayDetailRow(label = stringResource(style.metaTime), value = timeSummary)
        if (model.course.position.isNotBlank()) {
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
            TodayDetailRow(label = stringResource(style.metaRoom), value = model.course.position)
        }
        if (model.course.teacher.isNotBlank()) {
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
            TodayDetailRow(label = stringResource(style.metaTeacher), value = model.course.teacher)
        }
        model.course.credit?.takeIf { it.isNotBlank() }?.let { credit ->
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
            TodayDetailRow(label = stringResource(style.metaCredit), value = credit)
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
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 14.sp,
                fontWeight = appType().titleWeight
            ),
            color = colors.textPrimary,
            textAlign = TextAlign.End
        )
    }
}
