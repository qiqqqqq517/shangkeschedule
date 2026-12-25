package com.shangkeschedule.tool

import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.model.TimeSlotSchedule
import com.shangkeschedule.data.db.main.TimeSlot
import kotlinx.datetime.LocalDate

expect object CalendarAccountManager {
    /**
     * 将当前课表同步到系统日历
     */
    suspend fun syncCurrentTableToSystemCalendar(
        courses: List<CourseWithWeeks>,
        timeSlots: List<TimeSlot>,
        semesterStartDate: LocalDate,
        semesterTotalWeeks: Int,
        firstDayOfWeekInt: Int,
        alarmMinutes: Int?,
        skippedDates: Set<String>?,
        timeSlotSchedule: TimeSlotSchedule? = null
    ): Boolean
}
