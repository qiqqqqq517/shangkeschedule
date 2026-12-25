package com.shangkeschedule.data.parser

import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseErrorCode
import com.shangkeschedule.data.parser.UniversalScheduleParser.ParseResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExcelGridHeaderTest {

    @Test
    fun `parseGridTimetable recognizes full English weekday names`() {
        val grid = listOf(
            listOf("Section", "Monday", "Wednesday", "Friday"),
            listOf("第1-2节", "高等数学 张老师 教101 1-16周", "", "大学英语 李老师 教202 1-16周")
        )

        val result = ExcelGridScheduleParser.parseGridTimetable(grid)
        assertTrue(result is ParseResult.Success, "expected success but got: $result")
        val byName = result.model.courses.associateBy { it.name }
        assertEquals(1, byName["高等数学"]?.day)
        assertEquals(5, byName["大学英语"]?.day)
    }

    @Test
    fun `parseGridTimetable recognizes dotted English weekday abbreviations`() {
        val grid = listOf(
            listOf("Section", "Mon.", "Tues.", "Thurs."),
            listOf("第3-4节", "线性代数 王老师 教102 1-16周", "物理实验 赵老师 实验楼301 1-8周", "")
        )

        val result = ExcelGridScheduleParser.parseGridTimetable(grid)
        assertTrue(result is ParseResult.Success, "expected success but got: $result")
        val byName = result.model.courses.associateBy { it.name }
        assertEquals(1, byName["线性代数"]?.day)
        assertEquals(2, byName["物理实验"]?.day)
    }

    @Test
    fun `parseGridTimetable rejects non weekday English words`() {
        val grid = listOf(
            listOf("Section", "Month", "Sunny", "Friar"),
            listOf("第1-2节", "高等数学", "大学英语", "物理")
        )

        val result = ExcelGridScheduleParser.parseGridTimetable(grid)
        assertTrue(result is ParseResult.Error, "expected error but got: $result")
        assertEquals(ParseErrorCode.GRID_NOT_TIMETABLE, result.code)
    }
}
