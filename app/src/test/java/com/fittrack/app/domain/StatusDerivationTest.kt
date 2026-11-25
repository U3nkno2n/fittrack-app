package com.fittrack.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusDerivationTest {
    private val today = LocalDate.of(2026, 11, 25)
    private val goal = 8_000
    private val exercises = BodyweightWorkoutSchedule.forDay(DayOfWeek.WEDNESDAY).exercises
    private val schedule = WeeklySchedule.EMPTY.withType(DayOfWeek.WEDNESDAY.value, DayType.EXERCISE)
    private val completeWorkout = ExerciseCompletion(exercises.associate { it.id to true })

    private fun record(
        date: LocalDate,
        steps: Int,
        trackingStatus: TrackingStatus = TrackingStatus.OK,
        exerciseCompletion: ExerciseCompletion = ExerciseCompletion.EMPTY
    ) = DayRecord(
        date = date,
        steps = steps,
        trackingStatus = trackingStatus,
        exerciseCompletion = exerciseCompletion
    )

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

    @Test
    fun incompleteExerciseDayRemainsPendingToday() {
        val status = StatusDerivation.statusOf(
            record = record(today, goal),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7),
            schedule = schedule,
            exerciseTrackingStart = today
        )

        assertEquals(DayStatus.PENDING, status)
    }

    @Test
    fun fullyTrackedPastExerciseDayWithAnIncompleteWorkoutIsMissed() {
        val status = StatusDerivation.statusOf(
            record = record(today.minusDays(7), goal),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7),
            schedule = schedule,
            exerciseTrackingStart = today.minusDays(8)
        )

        assertEquals(DayStatus.MISSED, status)
    }

    @Test
    fun fullyTrackedPastExerciseDayWithEveryExerciseIsCompleted() {
        val status = StatusDerivation.statusOf(
            record = record(
                today.minusDays(7),
                goal,
                exerciseCompletion = completeWorkout
            ),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7),
            schedule = schedule,
            exerciseTrackingStart = today.minusDays(8)
        )

        assertEquals(DayStatus.COMPLETED, status)
    }

    @Test
    fun pastExerciseDayWithEveryExerciseButNoGoalIsMissed() {
        val status = StatusDerivation.statusOf(
            record = record(
                today.minusDays(7),
                goal - 1,
                exerciseCompletion = completeWorkout
            ),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7),
            schedule = schedule,
            exerciseTrackingStart = today.minusDays(8)
        )

        assertEquals(DayStatus.MISSED, status)
    }

    @Test
    fun restDayWithTheGoalIsCompletedWithoutExerciseCheckoffs() {
        val status = StatusDerivation.statusOf(
            record = record(today.minusDays(7), goal),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7),
            schedule = WeeklySchedule.EMPTY.withType(DayOfWeek.WEDNESDAY.value, DayType.REST),
            exerciseTrackingStart = today.minusDays(8)
        )

        assertEquals(DayStatus.COMPLETED, status)
    }

    @Test
    fun restDayBelowTheGoalFollowsTheExistingMissedRule() {
        val status = StatusDerivation.statusOf(
            record = record(today.minusDays(7), goal - 1),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7),
            schedule = WeeklySchedule.EMPTY.withType(DayOfWeek.WEDNESDAY.value, DayType.REST),
            exerciseTrackingStart = today.minusDays(8)
        )

        assertEquals(DayStatus.MISSED, status)
    }

    @Test
    fun untrackedLegacyExerciseDayRetainsStepOnlyCompletion() {
        val status = StatusDerivation.statusOf(
            record = record(today.minusDays(7), goal),
            goal = goal,
            today = today,
            historyStart = today.minusDays(7),
            schedule = schedule,
            exerciseTrackingStart = today
        )

        assertEquals(DayStatus.COMPLETED, status)
    }
}
