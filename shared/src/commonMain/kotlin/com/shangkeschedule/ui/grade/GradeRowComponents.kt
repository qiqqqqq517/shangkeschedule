package com.shangkeschedule.ui.grade

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shangkeschedule.data.db.main.Grade
import com.shangkeschedule.ui.components.AppSelectableCard
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appSpacing
import com.shangkeschedule.ui.theme.appType
import kotlin.math.round
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.grade_credit_value_fmt
import shangkeschedule.shared.generated.resources.grade_failed_badge
import shangkeschedule.shared.generated.resources.grade_point_badge_school
import shangkeschedule.shared.generated.resources.grade_point_value_fmt
import shangkeschedule.shared.generated.resources.grade_retake_badge
import shangkeschedule.shared.generated.resources.grade_source_import
import shangkeschedule.shared.generated.resources.grade_source_manual
import shangkeschedule.shared.generated.resources.grade_source_paste
import shangkeschedule.shared.generated.resources.grade_value_none

/** 汇总卡里的单个指标（数值 + 标签）。 */
@Composable
internal fun SummaryStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val tokens = appColors()
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = appType().emphasisWeight,
            color = tokens.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

/** 成绩行：课程名 + 成绩（右侧突出）+ 学分 / 性质 / 绩点 + 重修与不及格标记。 */
@Composable
internal fun GradeRow(
    grade: Grade,
    pointText: String?,
    pointFromSchool: Boolean,
    failed: Boolean,
    onClick: () -> Unit
) {
    val tokens = appColors()
    val noneText = stringResource(Res.string.grade_value_none)
    val sourceLabel = when (grade.source) {
        Grade.SOURCE_PASTE -> stringResource(Res.string.grade_source_paste)
        Grade.SOURCE_IMPORT -> stringResource(Res.string.grade_source_import)
        else -> stringResource(Res.string.grade_source_manual)
    }
    AppSelectableCard(
        selected = false,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = appSpacing().cardInner, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = grade.courseName,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val creditText = grade.credit?.let {
                        stringResource(Res.string.grade_credit_value_fmt, formatNumber(it))
                    }
                    if (creditText != null) {
                        Text(text = creditText, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                    }
                    grade.category?.let { category ->
                        Text(text = category, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                    }
                    Text(text = sourceLabel, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                    if (grade.isRetake) {
                        GradeBadge(text = stringResource(Res.string.grade_retake_badge), color = tokens.textSecondary)
                    }
                    if (failed) {
                        GradeBadge(text = stringResource(Res.string.grade_failed_badge), color = tokens.danger)
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = grade.scoreText ?: noneText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = appType().titleWeight,
                    color = tokens.primary
                )
                Text(
                    text = pointText?.let { stringResource(Res.string.grade_point_value_fmt, it) } ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                    modifier = Modifier.padding(top = 2.dp)
                )
                if (pointFromSchool && pointText != null) {
                    GradeBadge(
                        text = stringResource(Res.string.grade_point_badge_school),
                        color = tokens.primary
                    )
                }
            }
        }
    }
}

/** 小胶囊标记（重修 / 不及格等）。 */
@Composable
private fun GradeBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}

/** 两位小数（去掉多余的尾零），保证三端显示一致。 */
internal fun formatNumber(value: Double): String {
    val rounded = round(value * 100) / 100
    val intPart = rounded.toInt()
    val frac = round((rounded - intPart) * 100).toInt()
    return when {
        frac == 0 -> intPart.toString()
        frac % 10 == 0 -> "$intPart.${frac / 10}"
        frac < 10 -> "$intPart.0$frac"
        else -> "$intPart.$frac"
    }
}
