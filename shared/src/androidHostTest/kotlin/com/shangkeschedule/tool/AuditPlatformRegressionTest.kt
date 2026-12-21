package com.shangkeschedule.tool

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class AuditPlatformRegressionTest {

    @Test
    fun overlappingCoursesWithDistinctOccurrenceKeysAreNotDeduplicated() {
        val keyA = "00000001-00000002-00000003-00000004"
        val keyB = "0000000a-0000000b-0000000c-0000000d"
        val rowA = CalendarEventRow(1L, 1000L, 2000L, "课程A", "A101", CalendarOwnerMark.stampWithKey(keyA, "教师A"), 10)
        val rowB = CalendarEventRow(2L, 1000L, 3000L, "课程B", "B202", CalendarOwnerMark.stampWithKey(keyB, "教师B"), 10)
        val dupA = CalendarEventRow(3L, 1000L, 2000L, "课程A", "A101", CalendarOwnerMark.stampWithKey(keyA, "教师A"), 10)

        val index = indexCalendarEvents(listOf(rowA, rowB, dupA))
        assertEquals(2, index.byKey.size)
        assertEquals(1L, index.byKey.getValue(keyA).eventId)
        assertEquals(2L, index.byKey.getValue(keyB).eventId)
        assertEquals(listOf(3L), index.duplicateIds)
        assertEquals(keyA, CalendarOwnerMark.extractKey(rowA.description))
        assertEquals("教师A", CalendarOwnerMark.unmark(rowA.description))
        assertTrue(CalendarOwnerMark.isOwnedBy(rowA.description))
    }

    @Test
    fun boundedStreamReaderBoundaryAt32MiB() {
        val limit = 32L * 1024 * 1024
        val exact = ByteArray(limit.toInt())
        assertNotNull(ByteArrayInputStream(exact).readAtMostBytes(limit))

        val overByOne = ByteArray(limit.toInt() + 1)
        assertNull(ByteArrayInputStream(overByOne).readAtMostBytes(limit))
    }
}
