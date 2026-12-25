package com.shangkeschedule.ui.settings.quickactions.delete

import com.shangkeschedule.data.repository.SemesterDateCalculator
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QuickDeleteDateRangeTest {

    @Test
    fun `dates before semester start never map to week one`() {
        val semesterStart = "2026-09-07" // Monday
        val pairs = collectDateRangeWeekDayPairs(
            start = LocalDate.parse("2026-09-01"),
            end = LocalDate.parse("2026-09-06"),
            totalWeeks = 20
        ) { date ->
            SemesterDateCalculator.getWeekIndexAtDate(date, semesterStart, DayOfWeek.MONDAY.isoDayNumber)
        }
        assertTrue(pairs.isEmpty())
    }

    @Test
    fun `dates past total weeks are excluded`() {
        val semesterStart = "2026-09-07"
        val pairs = collectDateRangeWeekDayPairs(
            start = LocalDate.parse("2026-09-07"),
            end = LocalDate.parse("2026-09-25"),
            totalWeeks = 2
        ) { date ->
            SemesterDateCalculator.getWeekIndexAtDate(date, semesterStart, DayOfWeek.MONDAY.isoDayNumber)
        }
        assertTrue(pairs.isNotEmpty())
        assertTrue(pairs.all { (week, _) -> week in 1..2 })
        assertTrue(pairs.contains(2 to DayOfWeek.SUNDAY.isoDayNumber))
        assertTrue(pairs.none { (week, _) -> week > 2 })
    }

    @Test
    fun `non monday semester start and sunday week start match unified calculator`() {
        // 2026-09-09 is Wednesday
        val semesterStart = "2026-09-09"
        val mondayFirst = collectDateRangeWeekDayPairs(
            start = LocalDate.parse("2026-09-09"),
            end = LocalDate.parse("2026-09-15"),
            totalWeeks = 20
        ) { date ->
            SemesterDateCalculator.getWeekIndexAtDate(date, semesterStart, DayOfWeek.MONDAY.isoDayNumber)
        }
        assertTrue(mondayFirst.contains(1 to DayOfWeek.WEDNESDAY.isoDayNumber))
        assertTrue(mondayFirst.contains(1 to DayOfWeek.SUNDAY.isoDayNumber))
        assertTrue(mondayFirst.contains(2 to DayOfWeek.MONDAY.isoDayNumber))

        val sundayFirst = collectDateRangeWeekDayPairs(
            start = LocalDate.parse("2026-09-09"),
            end = LocalDate.parse("2026-09-14"),
            totalWeeks = 20
        ) { date ->
            SemesterDateCalculator.getWeekIndexAtDate(date, semesterStart, DayOfWeek.SUNDAY.isoDayNumber)
        }
        assertTrue(sundayFirst.contains(1 to DayOfWeek.WEDNESDAY.isoDayNumber))
        assertTrue(sundayFirst.contains(2 to DayOfWeek.SUNDAY.isoDayNumber))
        assertTrue(sundayFirst.contains(2 to DayOfWeek.MONDAY.isoDayNumber))
    }

    @Test
    fun `reversed date range returns empty set`() {
        val pairs = collectDateRangeWeekDayPairs(
            start = LocalDate.parse("2026-09-10"),
            end = LocalDate.parse("2026-09-01"),
            totalWeeks = 20
        ) { 1 }
        assertEquals(emptySet(), pairs)
    }
}
