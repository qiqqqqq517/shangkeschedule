package com.shangkeschedule.ui.settings.coursetables

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.shangkeschedule.ui.theme.appColors
import com.shangkeschedule.ui.theme.appShapes
import com.shangkeschedule.ui.theme.appType
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.check_circle_24px
import shangkeschedule.shared.generated.resources.couple_badge
import shangkeschedule.shared.generated.resources.favorite_24px
import shangkeschedule.shared.generated.resources.schedule_24px
import shangkeschedule.shared.generated.resources.semester_status_ongoing
import shangkeschedule.shared.generated.resources.semester_status_upcoming
import shangkeschedule.shared.generated.resources.status_semester_completed

/** 设计稿 .badge.success：success 实底胶囊 + 白字 + 12dp 图标。 */
@Composable
internal fun SuccessStatusBadge(
    text: String,
    icon: ImageVector
) {
    val colors = appColors()
    Row(
        modifier = Modifier
            .height(28.dp)
            .clip(appShapes().capsule)
            .background(colors.success)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textOnPrimary,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = appType().titleWeight),
            color = colors.textOnPrimary
        )
    }
}

/** 设计稿 .badge.outline.completed：白底描边胶囊 + success 对勾图标。 */
@Composable
internal fun CompletedBadge() {
    val colors = appColors()
    Row(
        modifier = Modifier
            .height(26.dp)
            .clip(appShapes().capsule)
            .background(colors.cardBgElevated)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = vectorResource(Res.drawable.check_circle_24px),
            contentDescription = null,
            tint = colors.success,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = stringResource(Res.string.status_semester_completed),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = appType().titleWeight),
            color = colors.textPrimary
        )
    }
}

/**
 * 历史学期状态徽标：按学期日期区间与今天自动判定——
 * 未开始 / 进行中 / 已完成；未设置开学日期时不显示徽标。
 */
@Composable
internal fun SemesterStatusBadge(semester: SemesterInfo) {
    val start = semester.startDate ?: return
    val end = semester.endDate ?: return
    val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    when {
        today < start -> HistoryStatusBadge(
            text = stringResource(Res.string.semester_status_upcoming),
            icon = vectorResource(Res.drawable.schedule_24px),
            tint = appColors().info
        )
        today > end -> CompletedBadge()
        else -> HistoryStatusBadge(
            text = stringResource(Res.string.semester_status_ongoing),
            icon = vectorResource(Res.drawable.schedule_24px),
            tint = appColors().success
        )
    }
}

/** 非完成态历史学期徽标（未开始 / 进行中）：白底描边胶囊 + 语义色图标。 */
@Composable
internal fun HistoryStatusBadge(
    text: String,
    icon: ImageVector,
    tint: Color
) {
    val colors = appColors()
    Row(
        modifier = Modifier
            .height(26.dp)
            .clip(appShapes().capsule)
            .background(colors.cardBgElevated)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = appType().titleWeight),
            color = colors.textPrimary
        )
    }
}

/** 情侣徽标：爱心图标 + 「情侣」文字胶囊。 */
@Composable
internal fun CoupleBadge() {
    val colors = appColors()
    Row(
        modifier = Modifier
            .height(26.dp)
            .clip(appShapes().capsule)
            .background(colors.dangerSoft)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = vectorResource(Res.drawable.favorite_24px),
            contentDescription = null,
            tint = colors.danger,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = stringResource(Res.string.couple_badge),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = appType().titleWeight),
            color = colors.danger
        )
    }
}
