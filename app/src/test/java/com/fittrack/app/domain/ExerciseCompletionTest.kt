package com.fittrack.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseCompletionTest {
    private val monday = LocalDate.of(2026, 11, 23)
    private val tuesday = LocalDate.of(2026, 11, 24)
    private val mondayExercises = BodyweightWorkoutSchedule.forDay(DayOfWeek.MONDAY).exercises

    @Test
    fun markingAnExerciseUpdatesItsProgress() {
        val completion = ExerciseCompletion(mapOf(mondayExercises.first().id to true))

        assertEquals(1, completion.completedCount(mondayExercises))
        assertFalse(completion.isComplete(mondayExercises))
    }

    @Test
    fun undoingAnExerciseKeepsTheDateExplicitlyTracked() {
        val completion = ExerciseCompletion(mapOf(mondayExercises.first().id to false))

        assertEquals(0, completion.completedCount(mondayExercises))
        assertFalse(completion.isEmpty)
        assertFalse(completion.isComplete(mondayExercises))
    }

    @Test
    fun completionIsSpecificToItsCalendarDate() {
        val mondayCompletion = ExerciseCompletion(mapOf(mondayExercises.first().id to true))
        val tuesdayCompletion = ExerciseCompletion.EMPTY
        val mondayRecord = DayRecord(
            date = monday,
            steps = 0,
            trackingStatus = TrackingStatus.OK,
            exerciseCompletion = mondayCompletion
        )
        val tuesdayRecord = DayRecord(
            date = tuesday,
            steps = 0,
            trackingStatus = TrackingStatus.OK,
            exerciseCompletion = tuesdayCompletion
        )

        assertEquals(1, mondayRecord.exerciseCompletion.completedCount(mondayExercises))
        assertEquals(0, tuesdayRecord.exerciseCompletion.completedCount(mondayExercises))
    }

    @Test
    fun everyPrescribedExerciseIsRequiredForCompletion() {
        val partial = ExerciseCompletion(
            mondayExercises.dropLast(1).associate { it.id to true }
        )
        val complete = ExerciseCompletion(
            mondayExercises.associate { it.id to true }
        )

        assertFalse(partial.isComplete(mondayExercises))
        assertTrue(complete.isComplete(mondayExercises))
    }

    @Test
    fun restDaysDoNotRequireAnExerciseChecklist() {
        val plan = WorkoutPlanner.forDate(monday, DayType.REST)

        assertEquals(DayType.REST, plan.dayType)
        assertFalse(plan.requiresExercises)
        assertTrue(plan.exercises.isEmpty())
    }

    @Test
    fun sundayRemainsFullRestEvenWhenTheScheduleSaysExercise() {
        val sunday = LocalDate.of(2026, 11, 29)
        val plan = WorkoutPlanner.forDate(sunday, DayType.EXERCISE)

        assertEquals(DayType.REST, plan.dayType)
        assertEquals("Full Rest", plan.focus)
        assertFalse(plan.requiresExercises)
        assertTrue(plan.exercises.isEmpty())
    }
}
