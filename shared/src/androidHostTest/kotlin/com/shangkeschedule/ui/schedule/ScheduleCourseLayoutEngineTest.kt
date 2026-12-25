package com.shangkeschedule.ui.schedule

import com.shangkeschedule.data.db.main.Course
import com.shangkeschedule.data.db.main.CourseWeek
import com.shangkeschedule.data.db.main.CourseWithWeeks
import com.shangkeschedule.data.db.main.TimeSlot
import com.shangkeschedule.data.model.schedule_style.ScheduleModeProto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalTime

class ScheduleCourseLayoutEngineTest {

    private val defaultSlots = listOf(
        TimeSlot(1, "08:00", "08:45", "t1"),
        TimeSlot(2, "08:55", "09:40", "t1"),
        TimeSlot(3, "10:00", "10:45", "t1"),
        TimeSlot(4, "10:55", "11:40", "t1")
    )

    private fun courseWithWeeks(
        id: String,
        tableId: String,
        day: Int,
        startSection: Int,
        endSection: Int,
        weeks: List<Int>
    ) = CourseWithWeeks(
        course = Course(
            id = id,
            courseTableId = tableId,
            name = id,
            teacher = "T",
            position = "R",
            day = day,
            startSection = startSection,
            endSection = endSection,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null,
            colorInt = 0,
            remark = ""
        ),
        weeks = weeks.map { CourseWeek(courseId = id, weekNumber = it) }
    )

    @Test
    fun `timeToGridScale and gridScaleToTime invert cleanly in 24h and section modes`() {
        val parsed = defaultSlots.sortedParsedTimeSlots()
        val mode24 = ScheduleModeProto.TIME_24H_MODE
        val modeSec = ScheduleModeProto.SECTION_MODE

        val time24 = LocalTime(9, 30)
        val scale24 = ScheduleCourseLayoutEngine.timeToGridScale(time24, parsed, mode24)
        assertEquals(10.5f, scale24)
        assertEquals(time24, ScheduleCourseLayoutEngine.gridScaleToTime(scale24 - 1f, parsed, mode24))

        // Out-of-bounds clamping in section mode
        assertEquals(1.0f, ScheduleCourseLayoutEngine.timeToGridScale(LocalTime(7, 0), parsed, modeSec))
        assertEquals(5.0f, ScheduleCourseLayoutEngine.timeToGridScale(LocalTime(18, 0), parsed, modeSec))
        assertEquals(LocalTime(8, 0), ScheduleCourseLayoutEngine.gridScaleToTime(-1f, parsed, modeSec))
        assertEquals(LocalTime(11, 40), ScheduleCourseLayoutEngine.gridScaleToTime(10f, parsed, modeSec))

        val midSlotScale = ScheduleCourseLayoutEngine.timeToGridScale(LocalTime(8, 0), parsed, modeSec)
        assertEquals(1.0f, midSlotScale)
        assertEquals(LocalTime(8, 0), ScheduleCourseLayoutEngine.gridScaleToTime(0f, parsed, modeSec))
    }

    @Test
    fun `mergeCourses splits overlapping active courses and keeps own table in left column`() {
        val foreign = courseWithWeeks(
            id = "foreign",
            tableId = "t_other",
            day = 1,
            startSection = 1,
            endSection = 2,
            weeks = listOf(1)
        )
        val own = courseWithWeeks(
            id = "own",
            tableId = "t1",
            day = 1,
            startSection = 1,
            endSection = 2,
            weeks = listOf(1)
        )

        val blocks = ScheduleCourseLayoutEngine.mergeCourses(
            courses = listOf(foreign, own),
            timeSlots = defaultSlots,
            currentWeek = 1,
            gridTableId = "t1",
            showTimeRanges = true
        )

        assertEquals(2, blocks.size)
        val ownBlock = blocks.first { it.courses.single().course.id == "own" }
        val foreignBlock = blocks.first { it.courses.single().course.id == "foreign" }
        assertEquals(0f to 2f, ownBlock.nonActiveRanges.single())
        assertEquals(1f to 2f, foreignBlock.nonActiveRanges.single())
        assertFalse(ownBlock.isForeignTable)
        assertTrue(foreignBlock.isForeignTable)
        assertEquals("8:00-9:40", ownBlock.displayTimeRange)
    }

    @Test
    fun `mergeCourses suppresses overlapping ghost courses while keeping non overlapping ghosts`() {
        val active = courseWithWeeks("active", "t1", day = 2, startSection = 1, endSection = 2, weeks = listOf(1))
        val overlappingGhost = courseWithWeeks(
            id = "ghost_hit",
            tableId = "t1",
            day = 2,
            startSection = 1,
            endSection = 2,
            weeks = listOf(2)
        )
        val freeGhost = courseWithWeeks(
            id = "ghost_free",
            tableId = "t1",
            day = 2,
            startSection = 3,
            endSection = 4,
            weeks = listOf(2)
        )

        val blocks = ScheduleCourseLayoutEngine.mergeCourses(
            courses = listOf(active, overlappingGhost, freeGhost),
            timeSlots = defaultSlots,
            currentWeek = 1,
            gridTableId = "t1"
        )

        val ids = blocks.map { it.courses.single().course.id }.toSet()
        assertEquals(setOf("active", "ghost_free"), ids)
        assertFalse(blocks.first { it.courses.single().course.id == "active" }.isVisualDemoted)
        assertTrue(blocks.first { it.courses.single().course.id == "ghost_free" }.isVisualDemoted)
    }

    @Test
    fun `resolveOriginalCourseDurationMinutes handles section custom and fallback courses`() {
        val parsed = defaultSlots.sortedParsedTimeSlots()
        val sectionCourse = courseWithWeeks("s1", "t1", day = 1, startSection = 1, endSection = 2, weeks = listOf(1))
            .course
        assertEquals(100, resolveOriginalCourseDurationMinutes(sectionCourse, parsed))

        val customCourse = sectionCourse.copy(
            isCustomTime = true,
            customStartTime = "14:00",
            customEndTime = "15:15"
        )
        assertEquals(75, resolveOriginalCourseDurationMinutes(customCourse, parsed))

        val fallbackCourse = sectionCourse.copy(
            startSection = 99,
            endSection = 100,
            isCustomTime = false,
            customStartTime = null,
            customEndTime = null
        )
        assertEquals(60, resolveOriginalCourseDurationMinutes(fallbackCourse, parsed))
    }

    @Test
    fun `resolve24HourEndSection handles exact hours minutes and midnight`() {
        assertEquals(10, resolve24HourEndSection(LocalTime(10, 0)))
        assertEquals(11, resolve24HourEndSection(LocalTime(10, 30)))
        assertEquals(1, resolve24HourEndSection(LocalTime(0, 30)))
        assertEquals(24, resolve24HourEndSection(LocalTime(0, 0)))
        assertEquals(24, resolve24HourEndSection(LocalTime(23, 59)))
        assertEquals(24, resolve24HourEndSection(LocalTime(1, 0), isTruncatedToMidnight = true))
    }
}
