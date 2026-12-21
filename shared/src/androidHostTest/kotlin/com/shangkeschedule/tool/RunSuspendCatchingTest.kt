package com.shangkeschedule.tool

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException

class RunSuspendCatchingTest {

    @Test
    fun returnsSuccessValue() {
        val result = runSuspendCatching { 42 }
        assertTrue(result.isSuccess)
        assertEquals(42, result.getOrNull())
    }

    @Test
    fun wrapsRegularExceptionAsFailure() {
        val error = IllegalStateException("boom")
        val result = runSuspendCatching<Unit> { throw error }
        assertTrue(result.isFailure)
        assertEquals(error, result.exceptionOrNull())
    }

    @Test
    fun rethrowsCancellationException() {
        assertFailsWith<CancellationException> {
            runSuspendCatching<Unit> { throw CancellationException("cancelled") }
        }
    }
}
