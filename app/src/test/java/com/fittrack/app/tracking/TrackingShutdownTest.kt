package com.fittrack.app.tracking

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrackingShutdownTest {
    @Test
    fun theServiceStopsBeforeTheAvailabilityBookkeepingRuns() = runTest {
        val events = mutableListOf<String>()

        TrackingShutdown(
            stopService = { events += "stop" },
            persist = {
                events += "persist-start"
                events += "persist-end"
            }
        ).run(backgroundScope)

        runCurrent()

        assertEquals(listOf("stop", "persist-start", "persist-end"), events)
    }

    @Test
    fun aFailingBookkeepingIsReportedAndDoesNotEscape() = runTest {
        val errors = mutableListOf<Throwable>()
        var stopped = false

        TrackingShutdown(
            stopService = { stopped = true },
            persist = { error("bookkeeping failed") },
            onError = { errors += it }
        ).run(backgroundScope)

        runCurrent()

        assertTrue(stopped)
        assertEquals(1, errors.size)
        assertEquals("bookkeeping failed", errors.first().message)
    }
}
