package com.fittrack.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayCompletionPolicyTest {
    private val monday = LocalDate.of(2026, 11, 23)
    private val tuesday = LocalDate.of(2026, 11, 24)
    private val goal = 8_000
    private val exercises = BodyweightWorkoutSchedule.forDay(DayOfWeek.MONDAY).exercises
    private val schedule = WeeklySchedule.EMPTY.withType(monday.dayOfWeek.value, DayType.EXERCISE)
    private val completeWorkout = ExerciseCompletion(exercises.associate { it.id to true })

    private fun policy(trackingStart: LocalDate = monday) = DayCompletionPolicy(
        goal = goal,
        schedule = schedule,
        exerciseTrackingStart = trackingStart
    )

    private fun record(
        date: LocalDate = monday,
        steps: Int = goal,
        trackingStatus: TrackingStatus = TrackingStatus.OK,
        completion: ExerciseCompletion = ExerciseCompletion.EMPTY,
        dayTypeOverride: DayType? = null
    ) = DayRecord(
        date = date,
        steps = steps,
        trackingStatus = trackingStatus,
        dayTypeOverride = dayTypeOverride,
        exerciseCompletion = completion
    )

    @Test
    fun exerciseDayWithGoalAndEveryExerciseIsComplete() {
        assertTrue(policy().isDayComplete(record(completion = completeWorkout)))
    }

    @Test
    fun exerciseDayWithOneExerciseIncompleteIsNotComplete() {
        val incomplete = ExerciseCompletion(
            exercises.dropLast(1).associate { it.id to true }
        )

        assertFalse(policy().isDayComplete(record(completion = incomplete)))
    }

    @Test
    fun exerciseDayWithEveryExerciseButNoGoalIsNotComplete() {
        assertFalse(
            policy().isDayComplete(
                record(steps = goal - 1, completion = completeWorkout)
            )
        )
    }

    @Test
    fun partiallyCompletedWorkoutIsNotComplete() {
        val partial = ExerciseCompletion(mapOf(exercises.first().id to true))

        assertFalse(policy().isDayComplete(record(completion = partial)))
    }

    @Test
    fun restDayWithTheGoalIsCompleteWithoutExerciseCheckoffs() {
        val restPolicy = DayCompletionPolicy(
            goal = goal,
            schedule = WeeklySchedule.EMPTY.withType(monday.dayOfWeek.value, DayType.REST),
            exerciseTrackingStart = monday
        )

        assertTrue(restPolicy.isDayComplete(record()))
    }

    @Test
    fun restDayBelowTheGoalIsNotComplete() {
        val restPolicy = DayCompletionPolicy(
            goal = goal,
            schedule = WeeklySchedule.EMPTY.withType(monday.dayOfWeek.value, DayType.REST),
            exerciseTrackingStart = monday
        )

        assertFalse(restPolicy.isDayComplete(record(steps = goal - 1)))
    }

    @Test
    fun completionIsScopedToItsCalendarDate() {
        assertTrue(policy().isDayComplete(record(completion = completeWorkout)))
        assertFalse(policy().isDayComplete(record(date = tuesday, completion = completeWorkout)))
    }

    @Test
    fun untrackedLegacyHistoryKeepsItsOriginalStepOnlyCompletion() {
        val legacyPolicy = policy(trackingStart = monday.plusDays(1))

        assertTrue(legacyPolicy.isDayComplete(record()))
    }

    @Test
    fun recordingAnExerciseOptsLegacyHistoryIntoExplicitWorkoutRules() {
        val legacyPolicy = policy(trackingStart = monday.plusDays(1))
        val partial = ExerciseCompletion(mapOf(exercises.first().id to true))

        assertFalse(legacyPolicy.isDayComplete(record(completion = partial)))
    }
}
