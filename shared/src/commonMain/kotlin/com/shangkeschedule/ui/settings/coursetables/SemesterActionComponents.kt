package com.shangkeschedule.ui.settings.coursetables

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.shangkeschedule.ui.components.AppCard
import com.shangkeschedule.ui.theme.LocalAppMotion
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appIconSize
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import com.shangkeschedule.ui.theme.claudeReadingSerif
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.archive_24px
import shangkeschedule.shared.generated.resources.arrow_drop_down_24px
import shangkeschedule.shared.generated.resources.chevron_right_24px
import shangkeschedule.shared.generated.resources.edit_24px
import shangkeschedule.shared.generated.resources.eyebrow_new_semester
import shangkeschedule.shared.generated.resources.hide_earlier_semesters
import shangkeschedule.shared.generated.resources.no_semester_configured
import shangkeschedule.shared.generated.resources.option_create_semester
import shangkeschedule.shared.generated.resources.option_create_semester_desc
import shangkeschedule.shared.generated.resources.option_import_semester
import shangkeschedule.shared.generated.resources.option_import_semester_desc
import shangkeschedule.shared.generated.resources.option_restore_backup
import shangkeschedule.shared.generated.resources.option_restore_backup_desc
import shangkeschedule.shared.generated.resources.title_add_semester_ways
import shangkeschedule.shared.generated.resources.upload_24px
import shangkeschedule.shared.generated.resources.view_earlier_semesters

/** 当前学期卡元信息行：14dp 图标 + 13sp 文案。 */
@Composable
internal fun SemesterMetaRow(
    icon: ImageVector,
    text: String
) {
    val colors = appColors()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

/** 主色实底按钮（查看课表）。 */
@Composable
internal fun HeroFilledButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = appColors()
    Row(
        modifier = modifier
            .height(42.dp)
            .clip(appShapes().chip)
            .background(colors.primary)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textOnPrimary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                fontWeight = appType().titleWeight
            ),
            color = colors.textOnPrimary
        )
    }
}

/** 次级按钮（学期设置）：secondary 底。 */
@Composable
internal fun HeroSecondaryButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = appColors()
    Row(
        modifier = modifier
            .height(42.dp)
            .clip(appShapes().chip)
            .background(MaterialTheme.colorScheme.secondary)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                fontWeight = appType().titleWeight
            ),
            color = colors.textPrimary
        )
    }
}

/** 统计项：18sp 展示衬线数值 + 11sp 单位标签。 */
@Composable
internal fun StatMini(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = appColors()
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineLarge.copy(
                fontSize = 18.sp,
                lineHeight = 20.sp
            ),
            color = colors.textPrimary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}

/** 幽灵操作按钮（查看 / 删除）：透明底，删除为 danger 色。 */
@Composable
internal fun GhostActionButton(
    text: String,
    icon: ImageVector,
    danger: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = appColors()
    val contentColor = if (danger) colors.danger else colors.textPrimary
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(appShapes().chip)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = appType().titleWeight
            ),
            color = contentColor
        )
    }
}

/** 「查看更早的学期」/「收起更早的学期」：44dp 虚线描边整宽按钮。 */
@Composable
internal fun MoreSemestersButton(expanded: Boolean, onClick: () -> Unit) {
    val colors = appColors()
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(LocalAppMotion.current.tokens.colorDurationMs),
        label = "moreSemestersArrow"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .dashedBorder(colors.divider, cornerRadius = 14.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = vectorResource(Res.drawable.arrow_drop_down_24px),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier
                .size(16.dp)
                .rotate(arrowRotation)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(
                if (expanded) Res.string.hide_earlier_semesters else Res.string.view_earlier_semesters
            ),
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
            color = colors.textSecondary
        )
    }
}

/** 新建学期方式卡：导入 / 手动创建 / 备份恢复。 */
@Composable
internal fun NewSemesterActionsCard(
    onCreateManually: () -> Unit,
    onImport: () -> Unit,
    onRestoreBackup: () -> Unit
) {
    val colors = appColors()
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(appSpacing().pageHorizontal),
            verticalArrangement = Arrangement.spacedBy(appSpacing().cardGap)
        ) {
            Text(
                text = stringResource(Res.string.eyebrow_new_semester),
                style = TextStyle(
                    fontFamily = claudeReadingSerif(),
                    fontSize = 10.sp,
                    fontWeight = appType().titleWeight,
                    letterSpacing = 0.12.em,
                    lineHeight = 12.sp
                ),
                color = colors.textSecondary
            )
            Text(
                text = stringResource(Res.string.title_add_semester_ways),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary
            )

            Column(verticalArrangement = Arrangement.spacedBy(appSpacing().sectionTitleGap)) {
                SemesterOptionItem(
                    icon = vectorResource(Res.drawable.upload_24px),
                    iconBg = colors.primarySoft,
                    iconFg = colors.primary,
                    title = stringResource(Res.string.option_import_semester),
                    desc = stringResource(Res.string.option_import_semester_desc),
                    onClick = onImport
                )
                SemesterOptionItem(
                    icon = vectorResource(Res.drawable.edit_24px),
                    iconBg = colors.successSoft,
                    iconFg = colors.success,
                    title = stringResource(Res.string.option_create_semester),
                    desc = stringResource(Res.string.option_create_semester_desc),
                    onClick = onCreateManually
                )
                SemesterOptionItem(
                    icon = vectorResource(Res.drawable.archive_24px),
                    iconBg = colors.inputBg,
                    iconFg = colors.textSecondary,
                    title = stringResource(Res.string.option_restore_backup),
                    desc = stringResource(Res.string.option_restore_backup_desc),
                    onClick = onRestoreBackup
                )
            }
        }
    }
}

/** 方式选项行：40dp 图标底 + 标题/描述 + 右箭头。 */
@Composable
private fun SemesterOptionItem(
    icon: ImageVector,
    iconBg: Color,
    iconFg: Color,
    title: String,
    desc: String,
    onClick: () -> Unit
) {
    val colors = appColors()
    val optionShape = appShapes().chip
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(optionShape)
            .background(colors.inputBg)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(optionShape)
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconFg,
                modifier = Modifier.size(appIconSize().small)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = appType().titleWeight),
                color = colors.textPrimary
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = colors.textSecondary
            )
        }
        Icon(
            imageVector = vectorResource(Res.drawable.chevron_right_24px),
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(16.dp)
        )
    }
}

/** 学期日期区间文本：yyyy.MM.dd - yyyy.MM.dd；未设置开学日期时返回提示文案。 */
@Composable
internal fun SemesterInfo.dateRangeText(): String {
    val start = startDate
    return if (start == null) {
        stringResource(Res.string.no_semester_configured)
    } else {
        val end = endDate ?: start
        "${start.toDotDateString()} - ${end.toDotDateString()}"
    }
}

private fun LocalDate.toDotDateString(): String {
    val month = month.number.toString().padStart(2, '0')
    val day = day.toString().padStart(2, '0')
    return "$year.$month.$day"
}

/** 虚线圆角描边：stroke 内缩半个线宽避免被裁剪。 */
internal fun Modifier.dashedBorder(
    color: Color,
    cornerRadius: Dp,
    strokeWidth: Dp = 1.dp
): Modifier = drawBehind {
    val strokePx = strokeWidth.toPx()
    val half = strokePx / 2f
    val radiusPx = cornerRadius.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(half, half),
        size = Size(size.width - strokePx, size.height - strokePx),
        cornerRadius = CornerRadius(radiusPx - half),
        style = Stroke(
            width = strokePx,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
        )
    )
}
