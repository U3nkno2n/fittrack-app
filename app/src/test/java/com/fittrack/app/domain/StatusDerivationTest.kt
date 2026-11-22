package com.fittrack.app.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusDerivationTest {
    private val today = LocalDate.of(2026, 11, 22)
    private val goal = 8_000

    private fun record(
        date: LocalDate,
        steps: Int,
        trackingStatus: TrackingStatus = TrackingStatus.OK
    ) = DayRecord(date = date, steps = steps, trackingStatus = trackingStatus)

    @Test
    fun stepsAtOrAboveGoalAreCompletedEvenWithPartialTracking() {
        val status = StatusDerivation.statusOf(
            record = record(today.minusDays(1), 8_000, TrackingStatus.PARTIAL),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7)
        )
        assertEquals(DayStatus.COMPLETED, status)
    }

    @Test
    fun todayBelowGoalIsPending() {
        val status = StatusDerivation.statusOf(
            record = record(today, 1_200),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7)
        )
        assertEquals(DayStatus.PENDING, status)
    }

    @Test
    fun pastDayBelowGoalWithGoodTrackingIsMissed() {
        val status = StatusDerivation.statusOf(
            record = record(today.minusDays(1), 1_200),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7)
        )
        assertEquals(DayStatus.MISSED, status)
    }

    @Test
    fun pastDayBelowGoalWithPartialTrackingIsTrackingGap() {
        val status = StatusDerivation.statusOf(
            record = record(today.minusDays(1), 1_200, TrackingStatus.PARTIAL),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7)
        )
        assertEquals(DayStatus.TRACKING_GAP, status)
    }

    @Test
    fun pastDayBelowGoalWithNoDataIsTrackingGap() {
        val status = StatusDerivation.statusOf(
            record = record(today.minusDays(1), 0, TrackingStatus.NO_DATA),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7)
        )
        assertEquals(DayStatus.TRACKING_GAP, status)
    }

    @Test
    fun futureDatesAreFutureAndNeverMissed() {
        val status = StatusDerivation.statusOf(
            record = record(today.plusDays(1), 0),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7)
        )
        assertEquals(DayStatus.FUTURE, status)
    }

    @Test
    fun futureDatesWithStepsAreStillFuture() {
        val status = StatusDerivation.statusOf(
            record = record(today.plusDays(1), 20_000),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7)
        )
        assertEquals(DayStatus.FUTURE, status)
    }

    @Test
    fun datesBeforeTrackingHistoryAreOutsideHistory() {
        val status = StatusDerivation.statusOf(
            record = record(today.minusDays(30), 0),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7)
        )
        assertEquals(DayStatus.OUTSIDE_HISTORY, status)
    }

    @Test
    fun withoutAHistoryStartEverythingIsOutsideHistory() {
        val status = StatusDerivation.statusOf(
            record = record(today, 9_000),
            goal = goal,
            today = today,
            historyStart = null
        )
        assertEquals(DayStatus.OUTSIDE_HISTORY, status)
    }
}
