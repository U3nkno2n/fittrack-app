package com.fittrack.app.ui.screens

import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExercisePrescription
import com.fittrack.app.domain.WorkoutDuration
import com.fittrack.app.domain.WorkoutTimeUnit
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
}
