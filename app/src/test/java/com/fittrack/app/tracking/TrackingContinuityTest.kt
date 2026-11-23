package com.fittrack.app.tracking

import com.fittrack.app.domain.TrackingStatus
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingContinuityTest {
    private val zone = ZoneId.of("UTC")
    private val day = LocalDate.of(2026, 11, 22)
    private val noonMs = day.atStartOfDay(zone).plusHours(12).toInstant().toEpochMilli()

    @Test
    fun withoutPreviousContactThereIsNoInterruption() {
        assertTrue(TrackingContinuity.interruptedDays(null, noonMs, zone).isEmpty())
    }

    @Test
    fun aShortGapIsNotAnInterruption() {
        val now = noonMs + TrackingContinuity.MIN_INTERRUPTION_MS - 1
        assertTrue(TrackingContinuity.interruptedDays(noonMs, now, zone).isEmpty())
    }

    @Test
    fun aLongGapOnTheSameDayMarksThatDayPartial() {
        val now = noonMs + TrackingContinuity.MIN_INTERRUPTION_MS
        val days = TrackingContinuity.interruptedDays(noonMs, now, zone)
        assertEquals(listOf(day.toEpochDay()), days)
        assertEquals(
            TrackingStatus.PARTIAL,
            TrackingContinuity.statusFor(days.first(), days.first(), days.last())
        )
    }

    @Test
    fun aGapAcrossMidnightCoversBothDays() {
        val afterMidnight = day.plusDays(1).atStartOfDay(zone).plusMinutes(2).toInstant().toEpochMilli()
        val days = TrackingContinuity.interruptedDays(noonMs, afterMidnight, zone)
        assertEquals(listOf(day.toEpochDay(), day.plusDays(1).toEpochDay()), days)
    }

    @Test
    fun untouchedDaysBetweenTheGapAreMarkedNoData() {
        val threeDaysLater = day.plusDays(2).atStartOfDay(zone).plusHours(1).toInstant().toEpochMilli()
        val days = TrackingContinuity.interruptedDays(noonMs, threeDaysLater, zone)
        assertEquals(3, days.size)
        assertEquals(
            TrackingStatus.PARTIAL,
            TrackingContinuity.statusFor(days.first(), days.first(), days.last())
        )
        assertEquals(
            TrackingStatus.NO_DATA,
            TrackingContinuity.statusFor(days[1], days.first(), days.last())
        )
        assertEquals(
            TrackingStatus.PARTIAL,
            TrackingContinuity.statusFor(days.last(), days.first(), days.last())
        )
    }
}
