package com.fittrack.app.tracking

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingAvailabilityTest {
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.of(2026, 11, 25)
    private val todayEpochDay = today.toEpochDay()

    private fun wallMsOf(date: LocalDate, hour: Int): Long =
        date.atStartOfDay(zone).plusHours(hour.toLong()).toInstant().toEpochMilli()

    @Test
    fun aDayWithoutAnyTrackingHistoryIsUnobserved() {
        val plan = TrackingAvailability.plan(lastSyncAt = null, today = todayEpochDay, zone = zone)

        assertEquals(emptyList<Long>(), plan.partiallyTrackedDays)
        assertEquals(listOf(todayEpochDay), plan.unobservedDays)
    }

    @Test
    fun aServiceThatWasAliveTodayOnlyMarksTodayAsPartiallyTracked() {
        val plan = TrackingAvailability.plan(
            lastSyncAt = wallMsOf(today, 9),
            today = todayEpochDay,
            zone = zone
        )

        assertEquals(listOf(todayEpochDay), plan.partiallyTrackedDays)
        assertTrue(plan.unobservedDays.isEmpty())
    }

    @Test
    fun daysAfterTheLastServiceContactAreUnobservedInsteadOfMissed() {
        val lastContact = today.minusDays(2)
        val plan = TrackingAvailability.plan(
            lastSyncAt = wallMsOf(lastContact, 23),
            today = todayEpochDay,
            historyStart = lastContact.toEpochDay(),
            zone = zone
        )

        assertEquals(listOf(lastContact.toEpochDay()), plan.partiallyTrackedDays)
        assertEquals(
            listOf(today.minusDays(1).toEpochDay(), todayEpochDay),
            plan.unobservedDays
        )
    }

    @Test
    fun aFullyTrackedPastDayIsNotDegradedByALaterOutage() {
        val lastContact = today.minusDays(3)
        val plan = TrackingAvailability.plan(
            lastSyncAt = wallMsOf(lastContact, 20),
            today = todayEpochDay,
            historyStart = lastContact.toEpochDay(),
            zone = zone
        )

        assertEquals(
            listOf(lastContact.toEpochDay()),
            plan.partiallyTrackedDays
        )
        assertEquals(
            (lastContact.plusDays(1).toEpochDay()..todayEpochDay).toList(),
            plan.unobservedDays
        )
    }

    @Test
    fun anOutageInsideOneDayDoesNotCreateUnobservedDays() {
        val plan = TrackingAvailability.plan(
            lastSyncAt = wallMsOf(today, 6),
            today = todayEpochDay,
            zone = zone
        )

        assertEquals(listOf(todayEpochDay), plan.partiallyTrackedDays)
        assertTrue(plan.unobservedDays.isEmpty())
    }

    @Test
    fun daysBeforeTheHistoryStartAreNeverClassified() {
        val plan = TrackingAvailability.plan(
            lastSyncAt = wallMsOf(today.minusDays(400), 12),
            today = todayEpochDay,
            historyStart = today.minusDays(5).toEpochDay(),
            zone = zone
        )

        assertTrue(plan.partiallyTrackedDays.isEmpty())
        assertEquals(
            (today.minusDays(5).toEpochDay()..todayEpochDay).toList(),
            plan.unobservedDays
        )
    }

    @Test
    fun withoutAHistoryOnlyTheCurrentDayIsClassified() {
        val plan = TrackingAvailability.plan(
            lastSyncAt = wallMsOf(today.minusDays(400), 12),
            today = todayEpochDay,
            historyStart = null,
            zone = zone
        )

        assertTrue(plan.partiallyTrackedDays.isEmpty())
        assertEquals(listOf(todayEpochDay), plan.unobservedDays)
    }
}
