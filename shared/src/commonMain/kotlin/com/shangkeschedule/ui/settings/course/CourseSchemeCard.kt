package com.shangkeschedule.ui.settings.course

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.model.DualColor
import com.shangkeschedule.ui.components.AppCard
import com.shangkeschedule.ui.components.AppTextField
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.a11y_delete_scheme
import shangkeschedule.shared.generated.resources.delete_24px
import shangkeschedule.shared.generated.resources.label_custom_time
import shangkeschedule.shared.generated.resources.label_day_of_week
import shangkeschedule.shared.generated.resources.label_position
import shangkeschedule.shared.generated.resources.label_remark
import shangkeschedule.shared.generated.resources.label_section_range_suffix
import shangkeschedule.shared.generated.resources.label_teacher
import shangkeschedule.shared.generated.resources.location_on_24px
import shangkeschedule.shared.generated.resources.person_24px
import shangkeschedule.shared.generated.resources.sticky_note_2_24px
import shangkeschedule.shared.generated.resources.week_days_full_names

/**
 * 课程方案卡片
 * 负责展示单个课程的时间、地点、老师等具体安排
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseSchemeCard(
    scheme: CourseScheme,
    courseColorMaps: List<DualColor>,
    timeSlots: List<TimeSlot>,
    onTeacherChange: (String) -> Unit,
    onPositionChange: (String) -> Unit,
    onRemarkChange: (String) -> Unit,
    onColorClick: () -> Unit,
    onTimeClick: () -> Unit,
    onWeeksClick: () -> Unit,
    onDayClick: () -> Unit,
    onRemoveClick: () -> Unit,
    onToggleCustomTime: (Boolean) -> Unit,
    showRemoveButton: Boolean
) {
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        shape = appShapes().menu,
        containerColor = appColors().cardBg
    ) {
        // 外层不能用 height(IntrinsicSize.Min)：它会把本 Row 高度锁进子项的 minIntrinsic
        // 高度，而右列内又叠了 weight + fillMaxHeight，intrinsic 阶段会低估高度，导致
        // 「上课周次」文本多行超出的部分被裁剪（实测全选周次时最后一行被截断）。改为
        // 常规布局后，行高由内容自然撑起，左色条 fillMaxHeight 仍与右侧等高对齐。
        Row(modifier = Modifier) {

            // 左侧颜色指示器块
            ColorIndicatorSection(
                colorIndex = scheme.colorIndex,
                colorMaps = courseColorMaps,
                onClick = onColorClick
            )

            // 右侧内容区
            Column(modifier = Modifier.padding(horizontal = appSpacing().cardInner, vertical = appSpacing().cardInner).weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(Res.string.label_custom_time),
                        style = MaterialTheme.typography.labelMedium,
                        color = appColors().textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    com.shangkeschedule.ui.components.AppSwitch(
                        checked = scheme.isCustomTime,
                        onCheckedChange = onToggleCustomTime
                    )
                    if (showRemoveButton) {
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(onClick = onRemoveClick) {
                            Icon(
                                vectorResource(Res.drawable.delete_24px),
                                contentDescription = stringResource(Res.string.a11y_delete_scheme),
                                tint = appColors().danger
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(appSpacing().listGap))

                // 教师输入（独立全宽行，与地点/备注等宽对齐）
                AppTextField(
                    value = scheme.teacher,
                    onValueChange = onTeacherChange,
                    placeholder = stringResource(Res.string.label_teacher),
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = {
                        Icon(
                            vectorResource(Res.drawable.person_24px),
                            contentDescription = null,
                            modifier = Modifier.size(appIconSize().small)
                        )
                    },
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(appSpacing().listGap))

                // 地点输入（统一柔和填充输入框）
                AppTextField(
                    value = scheme.position,
                    onValueChange = onPositionChange,
                    placeholder = stringResource(Res.string.label_position),
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(vectorResource(Res.drawable.location_on_24px), null, Modifier.size(appIconSize().small)) },
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(appSpacing().listGap))

                // 备注输入
                AppTextField(
                    value = scheme.remark,
                    onValueChange = onRemarkChange,
                    placeholder = stringResource(Res.string.label_remark),
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(imageVector = vectorResource(Res.drawable.sticky_note_2_24px), contentDescription = null, modifier = Modifier.size(appIconSize().small)) },
                    // 备注为多行文本：singleLine=false（AppTextField 默认 true，否则会把
                    // minLines/maxLines 覆盖成单行）。minLines=1 使其「有几行显示几行」——
                    // 短备注即一行，长备注自动撑到上限 5 行，避免空备注也占 3 行高度
                    singleLine = false,
                    minLines = 1,
                    maxLines = 5,
                    supportingText = {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "${scheme.remark.length} / 300",
                                modifier = Modifier.align(Alignment.CenterEnd),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                )

                Spacer(modifier = Modifier.height(appSpacing().sectionTitleGap))

                // 底部区域：时间与周次（此时周次内容多会撑开 Row 的高度，进而拉伸左侧颜色条）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(appSpacing().sectionTitleGap)
                ) {
                    // 时间显示逻辑
                    if (scheme.isCustomTime) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(appSpacing().listGap)
                        ) {
                            val dayNames = stringArrayResource(Res.array.week_days_full_names)
                            TimeSection(
                                dayName = stringResource(Res.string.label_day_of_week),
                                timeDesc = dayNames.getOrNull(scheme.day - 1) ?: "",
                                onClick = onDayClick,
                                modifier = Modifier.fillMaxWidth()
                            )
                            TimeSection(
                                dayName = stringResource(Res.string.label_custom_time),
                                timeDesc = "${scheme.customStartTime.ifBlank { "00:00" }}-${scheme.customEndTime.ifBlank { "00:00" }}",
                                onClick = onTimeClick,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        val dayNames = stringArrayResource(Res.array.week_days_full_names)
                        val startAlias = timeSlots.find { it.number == scheme.startSection }?.alias
                        val endAlias = timeSlots.find { it.number == scheme.endSection }?.alias
                        val startDisplay = startAlias ?: scheme.startSection.toString()
                        val endDisplay = endAlias ?: scheme.endSection.toString()

                        val sectionRangeSuffix = stringResource(Res.string.label_section_range_suffix)
                        val timeDesc = if (startDisplay == endDisplay) {
                            "$startDisplay $sectionRangeSuffix"
                        } else {
                            "$startDisplay-$endDisplay $sectionRangeSuffix"
                        }

                        TimeSection(
                            dayName = dayNames.getOrNull(scheme.day - 1) ?: "",
                            timeDesc = timeDesc,
                            onClick = onTimeClick,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }

                    // 周次展示（展示完整周次，撑起整个卡片高度）
                    WeekSection(
                        selectedWeeks = scheme.weeks,
                        onClick = onWeeksClick,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
