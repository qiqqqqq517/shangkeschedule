package com.shangkeschedule.tool

import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.model.TimeSlotSchedule
import kotlinx.datetime.LocalDate

/**
 * iOS 端系统日历同步降级桩：暂未接入 EventKit，返回 false 表示未执行写入。
 */
actual object CalendarAccountManager {
    actual suspend fun syncCurrentTableToSystemCalendar(
        courses: List<CourseWithWeeks>,
        timeSlots: List<TimeSlot>,
        semesterStartDate: LocalDate,
        semesterTotalWeeks: Int,
        firstDayOfWeekInt: Int,
        alarmMinutes: Int?,
        skippedDates: Set<String>?,
        timeSlotSchedule: TimeSlotSchedule?
    ): Boolean = false
}
