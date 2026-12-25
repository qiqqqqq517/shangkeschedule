package com.shangkeschedule.ui.schedule.components

import com.shangkeschedule.data.db.main.TimeSlot
import kotlinx.datetime.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduleGridMathTest {

    private fun slot(number: Int, start: String, end: String) = TimeSlot(
        number = number,
        startTime = start,
        endTime = end,
        courseTableId = "t1"
    )

    @Test
    fun sectionTextFormatsWholeAndFractionalValues() {
        assertEquals("1", 1.0f.toA11ySectionText())
        assertEquals("6.25", 6.25f.toA11ySectionText())
        assertEquals("10.5", 10.5f.toA11ySectionText())
    }

    @Test
    fun snapToGridStepUsesQuarterHourOrWholeSection() {
        assertEquals(8.25f, snapToGridStep(8.2f, is24HourMode = true), 0.0001f)
        assertEquals(8.5f, snapToGridStep(8.4f, is24HourMode = true), 0.0001f)
        assertEquals(8.0f, snapToGridStep(8.4f, is24HourMode = false), 0.0001f)
        assertEquals(9.0f, snapToGridStep(8.6f, is24HourMode = false), 0.0001f)
    }

    @Test
    fun currentSectionProgressHandles24HourMode() {
        val progress = computeCurrentSectionProgress(
            now = LocalTime(9, 30),
            timeSlots = emptyList(),
            is24HourMode = true,
            maxGridSections = 24
        )
        assertEquals(9.5f, progress ?: -1f, 0.0001f)
    }

    @Test
    fun currentSectionProgressInterpolatesInsideSlotAndSortsInput() {
        val slots = listOf(
            slot(2, "09:00", "09:45"),
            slot(1, "08:00", "08:40")
        )
        val inFirst = computeCurrentSectionProgress(
            now = LocalTime(8, 20),
            timeSlots = slots,
            is24HourMode = false,
            maxGridSections = 2
        )
        assertEquals(0.5f, inFirst ?: -1f, 0.0001f)

        val between = computeCurrentSectionProgress(
            now = LocalTime(8, 50),
            timeSlots = slots,
            is24HourMode = false,
            maxGridSections = 2
        )
        assertEquals(1.0f, between ?: -1f, 0.0001f)
    }

    @Test
    fun currentSectionProgressReturnsNullForMissingOrInvalidData() {
        assertNull(
            computeCurrentSectionProgress(
                now = null,
                timeSlots = listOf(slot(1, "08:00", "08:45")),
                is24HourMode = false,
                maxGridSections = 1
            )
        )
        assertNull(
            computeCurrentSectionProgress(
                now = LocalTime(8, 30),
                timeSlots = listOf(slot(1, "bad", "08:45"), slot(2, "10:00", "09:00")),
                is24HourMode = false,
                maxGridSections = 2
            )
        )
        assertNull(
            computeCurrentSectionProgress(
                now = LocalTime(8, 30),
                timeSlots = emptyList(),
                is24HourMode = false,
                maxGridSections = 0
            )
        )
    }
}
