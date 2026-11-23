package com.fittrack.app.tracking

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AttributionTest {
    private val utc = ZoneId.of("UTC")
    private val india = ZoneId.of("Asia/Calcutta")
    private val newYork = ZoneId.of("America/New_York")

    @Test
    fun aWallTimestampMapsToItsLocalDay() {
        val wallMs = Instant.parse("2026-11-22T12:00:00Z").toEpochMilli()
        assertEquals(
            LocalDate.of(2026, 11, 22).toEpochDay(),
            Attribution.epochDayOf(wallMs, utc)
        )
    }

    @Test
    fun theSameInstantCanFallOnADifferentLocalDay() {
        val wallMs = Instant.parse("2026-11-22T20:00:00Z").toEpochMilli()
        assertEquals(
            LocalDate.of(2026, 11, 22).toEpochDay(),
            Attribution.epochDayOf(wallMs, utc)
        )
        assertEquals(
            LocalDate.of(2026, 11, 23).toEpochDay(),
            Attribution.epochDayOf(wallMs, india)
        )
    }

    @Test
    fun aLocalMidnightBoundaryBelongsToTheNewDay() {
        val justBeforeMidnight = Instant.parse("2026-11-22T18:29:59Z").toEpochMilli()
        val justAfterMidnight = Instant.parse("2026-11-22T18:30:00Z").toEpochMilli()
        assertEquals(
            LocalDate.of(2026, 11, 22).toEpochDay(),
            Attribution.epochDayOf(justBeforeMidnight, india)
        )
        assertEquals(
            LocalDate.of(2026, 11, 23).toEpochDay(),
            Attribution.epochDayOf(justAfterMidnight, india)
        )
    }

    @Test
    fun aDaylightSavingJumpDoesNotShiftTheDay() {
        val beforeJump = Instant.parse("2026-03-08T04:30:00Z").toEpochMilli()
        val afterJump = Instant.parse("2026-03-08T07:30:00Z").toEpochMilli()
        assertEquals(
            LocalDate.of(2026, 3, 7).toEpochDay(),
            Attribution.epochDayOf(beforeJump, newYork)
        )
        assertEquals(
            LocalDate.of(2026, 3, 8).toEpochDay(),
            Attribution.epochDayOf(afterJump, newYork)
        )
    }

    @Test
    fun todayFollowsTheSystemClock() {
        val expected = Instant.ofEpochMilli(System.currentTimeMillis())
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .toEpochDay()
        val today = Attribution.todayEpochDay()
        assertTrue(today == expected || today == expected + 1)
    }

    @Test
    fun theTimeBaseConvertsMonotonicTimeToWallClockTime() {
        val base = TimeBase(anchorMonoNs = 5_000_000_000L, anchorWallMs = 1_700_000_000_000L)
        assertEquals(1_700_000_001_000L, base.wallMsOf(6_000_000_000L))
        assertEquals(1_699_999_999_000L, base.wallMsOf(4_000_000_000L))
    }

    @Test
    fun wallClockTimeConvertsBackToMonotonicTime() {
        val base = TimeBase(anchorMonoNs = 5_000_000_000L, anchorWallMs = 1_700_000_000_000L)
        val wallMs = 1_700_000_012_345L
        assertEquals(wallMs, base.wallMsOf(base.monoNsOf(wallMs)))
    }

    @Test
    fun theWallClockOffsetIsReported() {
        val base = TimeBase(anchorMonoNs = 5_000_000_000L, anchorWallMs = 1_700_000_000_000L)
        assertEquals(1_699_999_995_000L, base.wallMinusMonoMs())
    }
}
