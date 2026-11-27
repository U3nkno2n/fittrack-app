package com.fittrack.app.ui.screens

import com.fittrack.app.domain.DayStatus
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseCompletion
import com.fittrack.app.domain.ExercisePrescription
import com.fittrack.app.domain.FitTrackDayState
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WorkoutDuration
import com.fittrack.app.domain.WorkoutPlanner
import com.fittrack.app.domain.WorkoutTimeUnit
import com.fittrack.app.ui.WeekDayUi
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayScreenTest {
    @Test
    fun prescriptionsUseTheApprovedCompactFormat() {
        assertEquals(
            "3 × 12",
            prescriptionLabel(ExercisePrescription.Repetitions(sets = 3, repetitions = 12))
        )
        assertEquals(
            "3 × 40 s",
            prescriptionLabel(
                ExercisePrescription.Duration(
                    sets = 3,
                    duration = WorkoutDuration(40, WorkoutTimeUnit.SECONDS)
                )
            )
        )
        assertEquals(
            "25 min",
            prescriptionLabel(
                ExercisePrescription.Duration(
                    sets = null,
                    duration = WorkoutDuration(25, WorkoutTimeUnit.MINUTES)
                )
            )
        )
    }

    @Test
    fun workoutProgressUsesCompletedAndPrescribedCounts() {
        assertEquals("0/5 completed", workoutProgressLabel(completed = 0, total = 5))
        assertEquals("3/5 completed", workoutProgressLabel(completed = 3, total = 5))
        assertEquals("5/5 completed", workoutProgressLabel(completed = 5, total = 5))
    }

    @Test
    fun workoutProgressIndicatorUsesTheCompletedFraction() {
        assertEquals(0f, workoutProgressFraction(completed = 0, total = 5), 0.0001f)
        assertEquals(0.6f, workoutProgressFraction(completed = 3, total = 5), 0.0001f)
        assertEquals(1f, workoutProgressFraction(completed = 5, total = 5), 0.0001f)
        assertEquals(0f, workoutProgressFraction(completed = 0, total = 0), 0.0001f)
    }

    @Test
    fun configuredDayTypeDeterminesRecoveryLayout() {
        assertFalse(isRecoveryDay(DayType.EXERCISE))
        assertTrue(isRecoveryDay(DayType.REST))
    }

    @Test
    fun dashboardLabelsDistinguishRecordAvailabilityAndTrackingQuality() {
        val date = LocalDate.of(2026, 11, 24)

        assertEquals("No activity record", dashboardTrackingLabel(dayState(date, hasRecord = false)))
        assertEquals("Tracking", dashboardTrackingLabel(dayState(date, hasRecord = true)))
        assertEquals(
            "Partial tracking",
            dashboardTrackingLabel(
                dayState(
                    date = date,
                    hasRecord = true,
                    trackingStatus = TrackingStatus.PARTIAL
                )
            )
        )
        assertEquals(
            "No data",
            dashboardTrackingLabel(
                dayState(
                    date = date,
                    hasRecord = true,
                    trackingStatus = TrackingStatus.NO_DATA
                )
            )
        )
        assertEquals(
            "Outside history",
            dashboardTrackingLabel(dayState(date, hasRecord = false, status = DayStatus.OUTSIDE_HISTORY))
        )
        assertEquals(
            "Upcoming",
            dashboardTrackingLabel(dayState(date, hasRecord = false, status = DayStatus.FUTURE))
        )
    }

    @Test
    fun weekLabelsDistinguishMissingRowsFromRecordedZeroStepDays() {
        val date = LocalDate.of(2026, 11, 24)
        val missing = WeekDayUi(
            date = date,
            dayOfWeek = DayOfWeek.TUESDAY,
            steps = 0,
            status = DayStatus.MISSED,
            dayType = DayType.EXERCISE,
            trackingStatus = null,
            hasOverride = false,
            isToday = false,
            hasActivityRecord = false
        )
        val recorded = missing.copy(trackingStatus = TrackingStatus.OK, hasActivityRecord = true)

        assertEquals("No record", weekStatusLabel(missing))
        assertEquals("Missed", weekStatusLabel(recorded))
    }

    private fun dayState(
        date: LocalDate,
        hasRecord: Boolean,
        trackingStatus: TrackingStatus = TrackingStatus.OK,
        status: DayStatus = DayStatus.MISSED
    ): FitTrackDayState = FitTrackDayState(
        date = date,
        steps = 0,
        status = status,
        dayType = DayType.REST,
        estimatedKcal = 0.0,
        currentStreak = 0,
        longestStreak = 0,
        trackingStatus = trackingStatus,
        workoutPlan = WorkoutPlanner.forDate(date, DayType.REST),
        exerciseCompletion = ExerciseCompletion.EMPTY,
        hasActivityRecord = hasRecord,
        canEditWorkout = false
    )
}
