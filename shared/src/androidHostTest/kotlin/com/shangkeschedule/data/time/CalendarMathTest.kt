package com.shangkeschedule.data.time

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate

class CalendarMathTest {

    @Test
    fun `daysInMonth returns leap-year safe days and 0 for out of range`() {
        val expected = listOf(0, 31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31, 0)
        for (month in 0..13) {
            assertEquals(expected[month], daysInMonth(month), "month=$month")
        }
    }

    @Test
    fun `startOfWeek aligns across month and year boundaries`() {
        // 2025-01-01 is Wednesday
        assertEquals(LocalDate(2024, 12, 30), startOfWeek(LocalDate(2025, 1, 1), 1))
        assertEquals(LocalDate(2024, 12, 29), startOfWeek(LocalDate(2025, 1, 1), 7))
        // 2024-03-01 is Friday
        assertEquals(LocalDate(2024, 2, 26), startOfWeek(LocalDate(2024, 3, 1), 1))
        assertEquals(LocalDate(2024, 3, 1), startOfWeek(LocalDate(2024, 3, 1), 5))
    }

    @Test
    fun `startOfWeek clamps invalid firstDayOfWeek to 1 through 7`() {
        val wed = LocalDate(2025, 1, 1)
        assertEquals(startOfWeek(wed, 1), startOfWeek(wed, 0))
        assertEquals(startOfWeek(wed, 7), startOfWeek(wed, 9))
    }
}
