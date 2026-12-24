package com.shangkeschedule.service.notification.receiver

import com.shangkeschedule.data.model.AppSettingsModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseReminderDeliveryTest {

    @Test
    fun skipsPostingWhenReminderDisabledOrDateSkipped() = runBlocking {
        var posts = 0
        dispatchCourseReminder(
            readSettings = { AppSettingsModel(reminderEnabled = false) },
            courseDate = "2026-12-21",
            post = { posts++ }
        )
        dispatchCourseReminder(
            readSettings = { AppSettingsModel(reminderEnabled = true, skippedDates = setOf("2026-12-21")) },
            courseDate = "2026-12-21",
            post = { posts++ }
        )
        assertEquals(0, posts)
    }

    @Test
    fun postsOnlyWhenEnabledAndNotSkippedAndFailsClosedOnReadError() = runBlocking {
        var receivedCompat: Boolean? = null
        dispatchCourseReminder(
            readSettings = { AppSettingsModel(reminderEnabled = true, compatWearableSync = true) },
            courseDate = "2026-12-21",
            post = { receivedCompat = it }
        )
        assertEquals(true, receivedCompat)

        var postsOnError = 0
        val failed = runCatching {
            dispatchCourseReminder(
                readSettings = { error("read failed") },
                courseDate = "2026-12-21",
                post = { postsOnError++ }
            )
        }
        assertTrue(failed.isFailure)
        assertEquals(0, postsOnError)
    }
}
