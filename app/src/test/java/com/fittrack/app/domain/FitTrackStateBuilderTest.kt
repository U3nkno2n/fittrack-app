package com.fittrack.app.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FitTrackStateBuilderTest {
    private val today = LocalDate.of(2026, 11, 25)
    private val goal = 8_000
    private val historyStart = today.minusDays(10)
    private val schedule = WeeklySchedule.EMPTY.withType(today.dayOfWeek.value, DayType.REST)

    @Test
    fun todayStateExposesStepsStatusCaloriesAndStreaks() {
        val records = listOf(
            DayRecord(today.minusDays(1), goal, TrackingStatus.OK),
            DayRecord(today, 4_000, TrackingStatus.OK)
        )
        val state = FitTrackStateBuilder.build(
            records = records,
            schedule = schedule,
            goal = goal,
            today = today,
            historyStart = historyStart,
            storedLongestStreak = 0
        )
        assertEquals(4_000, state.steps)
        assertEquals(DayStatus.PENDING, state.status)
        assertEquals(DayType.REST, state.dayType)
        assertEquals(140.0, state.estimatedKcal, 0.0001)
        assertEquals(1, state.currentStreak)
        assertEquals(1, state.longestStreak)
    }

    @Test
    fun longestStreakKeepsTheStoredHighWaterMark() {
        val state = FitTrackStateBuilder.build(
            records = listOf(DayRecord(today, goal, TrackingStatus.OK)),
            schedule = schedule,
            goal = goal,
            today = today,
            historyStart = historyStart,
            storedLongestStreak = 9
        )
        assertEquals(9, state.longestStreak)
        assertEquals(DayStatus.COMPLETED, state.status)
    }

    @Test
    fun withoutAGoalTheDayIsPendingAndStreaksAreZero() {
        val state = FitTrackStateBuilder.build(
            records = listOf(DayRecord(today, 9_000, TrackingStatus.OK)),
            schedule = schedule,
            goal = 0,
            today = today,
            historyStart = historyStart,
            storedLongestStreak = 0
        )
        assertEquals(DayStatus.PENDING, state.status)
        assertEquals(0, state.currentStreak)
        assertEquals(0, state.longestStreak)
    }

    @Test
    fun exerciseDayWithTheGoalButNoCompletedExercisesIsPending() {
        val exerciseSchedule = WeeklySchedule.EMPTY.withType(
            today.dayOfWeek.value,
            DayType.EXERCISE
        )
        val state = FitTrackStateBuilder.build(
            records = listOf(DayRecord(today, goal, TrackingStatus.OK)),
            schedule = exerciseSchedule,
            goal = goal,
            today = today,
            historyStart = historyStart,
            storedLongestStreak = 0,
            exerciseTrackingStart = today
        )

        assertEquals(DayStatus.PENDING, state.status)
        assertEquals(DayType.EXERCISE, state.dayType)
        assertEquals(5, state.workoutPlan.exercises.size)
    }

    @Test
    fun missingSelectedDateIsNotReportedAsAnActivityRecord() {
        val state = FitTrackStateBuilder.build(
            records = emptyList(),
            schedule = schedule,
            goal = goal,
            today = today,
            historyStart = historyStart,
            storedLongestStreak = 0,
            selectedDate = today.minusDays(1)
        )

        assertFalse(state.hasActivityRecord)
        assertEquals(DayStatus.MISSED, state.status)
    }

    @Test
    fun recordedZeroStepDateIsReportedAsAnActivityRecord() {
        val state = FitTrackStateBuilder.build(
            records = listOf(DayRecord(today.minusDays(1), 0, TrackingStatus.OK)),
            schedule = schedule,
            goal = goal,
            today = today,
            historyStart = historyStart,
            storedLongestStreak = 0,
            selectedDate = today.minusDays(1)
        )

        assertTrue(state.hasActivityRecord)
    }

    @Test
    fun futureWorkoutIsReadOnly() {
        val future = today.plusDays(1)
        val state = FitTrackStateBuilder.build(
            records = emptyList(),
            schedule = WeeklySchedule.EMPTY.withType(future.dayOfWeek.value, DayType.EXERCISE),
            goal = goal,
            today = today,
            historyStart = historyStart,
            storedLongestStreak = 0,
            selectedDate = future,
            exerciseTrackingStart = today
        )

        assertFalse(state.canEditWorkout)
    }

    @Test
    fun eligibleLegacyWorkoutRemainsEditable() {
        val monday = today.minusDays(2)
        val state = FitTrackStateBuilder.build(
            records = listOf(DayRecord(monday, 0, TrackingStatus.OK)),
            schedule = WeeklySchedule.EMPTY.withType(monday.dayOfWeek.value, DayType.EXERCISE),
            goal = goal,
            today = today,
            historyStart = monday,
            storedLongestStreak = 0,
            selectedDate = monday,
            exerciseTrackingStart = today
        )

        assertTrue(state.canEditWorkout)
    }

    @Test
    fun selectedDateExposesItsOwnStepsAndExerciseCompletion() {
        val monday = today.minusDays(2)
        val mondayExercises = BodyweightWorkoutSchedule.forDay(monday.dayOfWeek).exercises
        val completion = ExerciseCompletion(mapOf(mondayExercises.first().id to true))
        val state = FitTrackStateBuilder.build(
            records = listOf(
                DayRecord(
                    date = monday,
                    steps = 4_000,
                    trackingStatus = TrackingStatus.OK,
                    exerciseCompletion = completion
                )
            ),
            schedule = WeeklySchedule.EMPTY,
            goal = goal,
            today = today,
            historyStart = historyStart,
            storedLongestStreak = 0,
            selectedDate = monday,
            exerciseTrackingStart = monday
        )

        assertEquals(monday, state.date)
        assertEquals(4_000, state.steps)
        assertEquals(DayStatus.MISSED, state.status)
        assertEquals(completion, state.exerciseCompletion)
    }
}
