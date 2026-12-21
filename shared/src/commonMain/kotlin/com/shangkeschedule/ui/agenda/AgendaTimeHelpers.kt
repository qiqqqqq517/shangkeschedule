package com.shangkeschedule.ui.agenda

import androidx.compose.runtime.Composable
import com.shangkeschedule.tool.TimeTextUtils
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import shangkeschedule.shared.generated.resources.Res
import shangkeschedule.shared.generated.resources.agenda_duration_hours
import shangkeschedule.shared.generated.resources.agenda_duration_minutes

/** 时间轴分组：0 全天 / 1 上午 / 2 下午 / 3 晚上。 */
internal const val GROUP_ALL_DAY = 0
internal const val GROUP_MORNING = 1
internal const val GROUP_AFTERNOON = 2
internal const val GROUP_EVENING = 3

/** 日程状态：0 已结束 / 1 进行中 / 2 未开始。 */
internal const val STATUS_FINISHED = 0
internal const val STATUS_ONGOING = 1
internal const val STATUS_UPCOMING = 2

/** 时间选择器在输入无法解析时的回落基准：12:00。 */
internal const val DEFAULT_PICKER_MINUTES = 12 * 60

/** 时间轴分组：全天 / 上午 / 下午 / 晚上。 */
internal fun entryGroup(entry: AgendaEntry): Int {
    if (entry.isAllDay) return GROUP_ALL_DAY
    val hour = entry.startTime?.substringBefore(":")?.toIntOrNull() ?: return GROUP_MORNING
    return when {
        hour < 12 -> GROUP_MORNING
        hour < 18 -> GROUP_AFTERNOON
        else -> GROUP_EVENING
    }
}

/** 计算条目状态：已结束 / 进行中 / 未开始。 */
internal fun entryStatus(
    entry: AgendaEntry,
    selectedDate: LocalDate,
    today: LocalDate,
    nowMinutes: Int
): Int {
    if (selectedDate < today) return STATUS_FINISHED
    if (selectedDate > today) return STATUS_UPCOMING
    if (entry.isAllDay) return STATUS_ONGOING
    val start = parseMinutes(entry.startTime) ?: return STATUS_UPCOMING
    val end = parseMinutes(entry.endTime) ?: start
    return when {
        nowMinutes > end -> STATUS_FINISHED
        nowMinutes >= start -> STATUS_ONGOING
        else -> STATUS_UPCOMING
    }
}

internal fun parseMinutes(time: String?): Int? = TimeTextUtils.parseMinutesOfDayOrNull(time)

internal fun currentMinutesOfDay(): Int {
    val time = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).time
    return time.hour * 60 + time.minute
}

internal fun hourText(hour: Int, lastHour: Boolean): String =
    hour.toString().padStart(2, '0') + if (lastHour) ":59" else ":00"

@Composable
internal fun durationText(startTime: String, endTime: String): String {
    val start = parseMinutes(startTime) ?: 0
    val end = parseMinutes(endTime) ?: 0
    val diff = (end - start).coerceAtLeast(0)
    val hours = diff / 60
    val minutes = diff % 60
    return when {
        hours > 0 && minutes > 0 ->
            stringResource(Res.string.agenda_duration_hours, hours) +
                stringResource(Res.string.agenda_duration_minutes, minutes)
        hours > 0 -> stringResource(Res.string.agenda_duration_hours, hours)
        else -> stringResource(Res.string.agenda_duration_minutes, minutes)
    }
}
