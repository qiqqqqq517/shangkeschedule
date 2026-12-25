package com.shangkeschedule.tool

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class LunarCalendarTest {

    @Test
    fun `toLunar handles base date spring festival eve and leap month`() {
        assertEquals(LunarDate(1900, 1, 1, false), LunarCalendar.toLunar(LocalDate(1900, 1, 31)))
        assertEquals(LunarDate(2024, 1, 1, false), LunarCalendar.toLunar(LocalDate(2024, 2, 10)))
        assertEquals(LunarDate(2023, 12, 30, false), LunarCalendar.toLunar(LocalDate(2024, 2, 9)))
        assertEquals(LunarDate(2023, 2, 1, true), LunarCalendar.toLunar(LocalDate(2023, 3, 22)))
        assertEquals("闰二月初一", LunarCalendar.lunarText(LocalDate(2023, 3, 22)))
    }

    @Test
    fun `solar and lunar festivals are resolved correctly`() {
        assertEquals("元旦", LunarCalendar.solarFestival(LocalDate(2024, 1, 1)))
        assertEquals("国庆节", LunarCalendar.solarFestival(LocalDate(2024, 10, 1)))
        assertNull(LunarCalendar.solarFestival(LocalDate(2024, 10, 2)))

        assertEquals("春节", LunarCalendar.lunarFestival(LocalDate(2024, 2, 10)))
        assertEquals("除夕", LunarCalendar.lunarFestival(LocalDate(2024, 2, 9)))
        // Leap months do not carry lunar festival names
        assertNull(LunarCalendar.lunarFestival(LocalDate(2023, 3, 22)))
    }

    @Test
    fun `solarTermName and dayLabel follow documented precedence`() {
        val febTerms = (1..29).mapNotNull { LunarCalendar.solarTermName(LocalDate(2024, 2, it)) }
        assertTrue(febTerms.contains("立春"))
        assertTrue(febTerms.contains("雨水"))
        assertNotNull(LunarCalendar.solarTermName(LocalDate(2024, 2, 4)))

        assertEquals("春节", LunarCalendar.dayLabel(LocalDate(2024, 2, 10)))
        assertEquals("除夕", LunarCalendar.dayLabel(LocalDate(2024, 2, 9)))
        assertEquals("元旦", LunarCalendar.dayLabel(LocalDate(2024, 1, 1)))
        assertEquals("闰二月", LunarCalendar.dayLabel(LocalDate(2023, 3, 22)))
        assertEquals("初二", LunarCalendar.dayLabel(LocalDate(2024, 2, 11)))
    }
}
