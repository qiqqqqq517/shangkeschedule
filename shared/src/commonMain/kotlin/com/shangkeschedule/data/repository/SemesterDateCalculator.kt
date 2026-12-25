package com.shangkeschedule.data.repository

import com.shangkeschedule.tool.AppLog
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.format.char
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

private const val TAG = "SemesterDateCalculator"

/**
 * 学期周次与开学日期纯日历计算器。
 * 从 [AppSettingsRepository] 拆出，保持与 DataStore / Room 无耦合，便于独立单测与复用。
 */
internal object SemesterDateCalculator {

    val DATE_FORMATTER = LocalDate.Format {
        year()
        char('-')
        monthNumber()
        char('-')
        day()
    }

    /**
     * 核心周次偏移算法：计算 [targetDate] 相对开学日期 [startDateStr] 所在的周次（从 1 开始）。
     */
    fun getWeekIndexAtDate(
        targetDate: LocalDate,
        startDateStr: String?,
        firstDayOfWeekInt: Int
    ): Int? {
        if (startDateStr.isNullOrEmpty() || firstDayOfWeekInt !in 1..7) return null
        return try {
            val targetFirstDayOfWeek = DayOfWeek(firstDayOfWeekInt)
            val parsedStartDate = LocalDate.parse(startDateStr, DATE_FORMATTER)

            val alignedStartDate = getPreviousOrSameDayOfWeek(parsedStartDate, targetFirstDayOfWeek)
            val alignedTargetDate = getPreviousOrSameDayOfWeek(targetDate, targetFirstDayOfWeek)

            val diffDays = alignedTargetDate.toEpochDays() - alignedStartDate.toEpochDays()
            val diffWeeks = (diffDays / 7).toInt()
            diffWeeks + 1
        } catch (e: IllegalArgumentException) {
            AppLog.e(TAG, "计算目标日期周次失败（日期或参数非法）", e)
            null
        }
    }

    /**
     * 根据目标当前周数 [week] 与每周起始日 [firstDayOfWeekInt] 反推开学日期字符串（yyyy-MM-dd）。
     */
    fun calculateSemesterStartDate(
        week: Int,
        firstDayOfWeekInt: Int,
        today: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    ): String {
        val firstDayOfWeek = DayOfWeek(firstDayOfWeekInt.coerceIn(1, 7))
        val startOfThisWeek = getPreviousOrSameDayOfWeek(today, firstDayOfWeek)
        val daysToSubtract = (week - 1) * 7
        val semesterStartDate = LocalDate.fromEpochDays(startOfThisWeek.toEpochDays() - daysToSubtract)
        return semesterStartDate.format(DATE_FORMATTER)
    }

    /**
     * 对齐日期到不晚于 [date] 的最近一个 [targetDayOfWeek]。
     */
    fun getPreviousOrSameDayOfWeek(date: LocalDate, targetDayOfWeek: DayOfWeek): LocalDate {
        val currentDay = date.dayOfWeek.isoDayNumber
        val targetDay = targetDayOfWeek.isoDayNumber
        val daysToSubtract = if (currentDay >= targetDay) {
            currentDay - targetDay
        } else {
            7 - (targetDay - currentDay)
        }
        return LocalDate.fromEpochDays(date.toEpochDays() - daysToSubtract)
    }
}
