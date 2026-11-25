package com.fittrack.app.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class StreakCalculatorTest {
    private val today = LocalDate.of(2026, 11, 25)
    private val goal = 8_000
    private val historyStart = today.minusDays(30)

    private fun record(
        date: LocalDate,
        steps: Int,
        trackingStatus: TrackingStatus = TrackingStatus.OK,
        dayTypeOverride: DayType? = null,
        exerciseCompletion: ExerciseCompletion = ExerciseCompletion.EMPTY
    ) = DayRecord(
        date = date,
        steps = steps,
        trackingStatus = trackingStatus,
        dayTypeOverride = dayTypeOverride,
        exerciseCompletion = exerciseCompletion
    )

    private fun completed(date: LocalDate, dayTypeOverride: DayType? = null) =
        record(date, goal, TrackingStatus.OK, dayTypeOverride)

    private fun completedExercise(date: LocalDate) = record(
        date = date,
        steps = goal,
        trackingStatus = TrackingStatus.OK,
        exerciseCompletion = ExerciseCompletion(
            BodyweightWorkoutSchedule.forDay(date.dayOfWeek).exercises.associate { it.id to true }
        )
    )

    @Test
    fun completedExerciseDayCountsAsOneStreakDay() {
        val records = listOf(completed(today.minusDays(1), DayType.EXERCISE))
        assertEquals(
            1,
            StreakCalculator.currentStreak(records, goal, today, historyStart)
        )
    }

    @Test
    fun completedRestDayCountsAsOneStreakDay() {
        val records = listOf(completed(today.minusDays(1), DayType.REST))
        assertEquals(
            1,
            StreakCalculator.currentStreak(records, goal, today, historyStart)
        )
    }

    @Test
    fun exerciseAndRestDaysHaveIdenticalStreakEffects() {
        val exercise = listOf(
            completed(today.minusDays(3), DayType.EXERCISE),
            completed(today.minusDays(2), DayType.EXERCISE),
            completed(today.minusDays(1), DayType.EXERCISE)
        )
        val rest = listOf(
            completed(today.minusDays(3), DayType.REST),
            completed(today.minusDays(2), DayType.REST),
            completed(today.minusDays(1), DayType.REST)
        )
        assertEquals(
            StreakCalculator.currentStreak(exercise, goal, today, historyStart),
            StreakCalculator.currentStreak(rest, goal, today, historyStart)
        )
        assertEquals(
            StreakCalculator.longestStreak(exercise, goal, today, historyStart),
            StreakCalculator.longestStreak(rest, goal, today, historyStart)
        )
    }

    @Test
    fun restDayWithoutTheGoalBreaksTheStreak() {
        val records = listOf(
            completed(today.minusDays(2), DayType.EXERCISE),
            record(today.minusDays(1), goal - 1, TrackingStatus.OK, DayType.REST)
        )
        assertEquals(
            0,
            StreakCalculator.currentStreak(records, goal, today, historyStart)
        )
    }

    @Test
    fun pendingTodayNeitherIncreasesNorBreaksTheStreak() {
        val records = listOf(
            completed(today.minusDays(2)),
            completed(today.minusDays(1)),
            record(today, 100)
        )
        assertEquals(
            2,
            StreakCalculator.currentStreak(records, goal, today, historyStart)
        )
    }

    @Test
    fun completedTodayExtendsTheStreak() {
        val records = listOf(
            completed(today.minusDays(2)),
            completed(today.minusDays(1)),
            completed(today)
        )
        assertEquals(
            3,
            StreakCalculator.currentStreak(records, goal, today, historyStart)
        )
    }

    @Test
    fun completedDayAfterABreakStartsANewStreakAtOne() {
        val records = listOf(
            completed(today.minusDays(5)),
            completed(today.minusDays(4)),
            record(today.minusDays(3), 10),
            record(today.minusDays(2), 0),
            completed(today.minusDays(1))
        )
        assertEquals(
            1,
            StreakCalculator.currentStreak(records, goal, today, historyStart)
        )
    }

    @Test
    fun trackingGapBreaksTheStreak() {
        val records = listOf(
            completed(today.minusDays(2)),
            record(today.minusDays(1), 100, TrackingStatus.PARTIAL)
        )
        assertEquals(
            0,
            StreakCalculator.currentStreak(records, goal, today, historyStart)
        )
    }

    @Test
    fun futureDatesAreExcludedFromStreakEvaluation() {
        val records = listOf(
            completed(today.minusDays(1)),
            record(today.plusDays(1), 0),
            record(today.plusDays(2), 0)
        )
        assertEquals(
            1,
            StreakCalculator.currentStreak(records, goal, today, historyStart)
        )
        assertEquals(
            1,
            StreakCalculator.longestStreak(records, goal, today, historyStart)
        )
    }

    @Test
    fun datesBeforeHistoryStartDoNotCountTowardsStreaks() {
        val records = listOf(
            completed(today.minusDays(10)),
            completed(today.minusDays(1))
        )
        assertEquals(
            1,
            StreakCalculator.currentStreak(records, goal, today, historyStart)
        )
    }

    @Test
    fun longestStreakFindsTheBestHistoricalRun() {
        val records = listOf(
            completed(today.minusDays(6)),
            completed(today.minusDays(5)),
            completed(today.minusDays(4)),
            record(today.minusDays(3), 0),
            completed(today.minusDays(2)),
            completed(today.minusDays(1))
        )
        assertEquals(
            3,
            StreakCalculator.longestStreak(records, goal, today, historyStart)
        )
    }

    @Test
    fun longestStreakIsAHighWaterMarkAndNeverDecreases() {
        val stored = 12
        assertEquals(12, StreakCalculator.mergeHighWater(stored, 3))
        assertEquals(14, StreakCalculator.mergeHighWater(stored, 14))
    }

    @Test
    fun changingHistoricalClassificationDoesNotChangeStreaks() {
        val before = listOf(
            completed(today.minusDays(2), DayType.EXERCISE),
            completed(today.minusDays(1), DayType.REST)
        )
        val after = listOf(
            completed(today.minusDays(2), DayType.REST),
            completed(today.minusDays(1), DayType.EXERCISE)
        )
        assertEquals(
            StreakCalculator.currentStreak(before, goal, today, historyStart),
            StreakCalculator.currentStreak(after, goal, today, historyStart)
        )
        assertEquals(
            StreakCalculator.longestStreak(before, goal, today, historyStart),
            StreakCalculator.longestStreak(after, goal, today, historyStart)
        )
    }

    @Test
    fun restDayWithTheGoalIsCompletedAndCountsLikeAnExerciseDay() {
        val records = listOf(record(today.minusDays(1), goal, TrackingStatus.OK, DayType.REST))
        assertEquals(
            1,
            StreakCalculator.currentStreak(records, goal, today, historyStart)
        )
        assertEquals(
            1,
            StreakCalculator.longestStreak(records, goal, today, historyStart)
        )
    }

    @Test
    fun completedExerciseAndRestDaysEachContributeOneNewRuleStreakDay() {
        val exercise = listOf(completedExercise(today.minusDays(1)))
        val rest = listOf(
            record(
                today.minusDays(1),
                goal,
                TrackingStatus.OK,
                DayType.REST
            )
        )

        assertEquals(
            1,
            StreakCalculator.currentStreak(
                exercise,
                goal,
                today,
                historyStart,
                WeeklySchedule.EMPTY,
                today.minusDays(2)
            )
        )
        assertEquals(
            1,
            StreakCalculator.currentStreak(
                rest,
                goal,
                today,
                historyStart,
                WeeklySchedule.EMPTY,
                today.minusDays(2)
            )
        )
        assertEquals(
            2,
            StreakCalculator.currentStreak(
                listOf(
                    completedExercise(today.minusDays(1)),
                    record(today, goal, TrackingStatus.OK, DayType.REST)
                ),
                goal,
                today,
                historyStart,
                WeeklySchedule.EMPTY,
                today.minusDays(2)
            )
        )
    }

    @Test
    fun exerciseDayWithTheGoalButAnIncompleteWorkoutDoesNotCount() {
        val records = listOf(completed(today.minusDays(1)))

        assertEquals(
            0,
            StreakCalculator.currentStreak(
                records,
                goal,
                today,
                historyStart,
                WeeklySchedule.EMPTY,
                today.minusDays(2)
            )
        )
    }

    @Test
    fun pendingExerciseTodayNeitherIncreasesNorBreaksTheStreak() {
        val records = listOf(
            completedExercise(today.minusDays(1)),
            record(today, goal)
        )

        assertEquals(
            1,
            StreakCalculator.currentStreak(
                records,
                goal,
                today,
                historyStart,
                WeeklySchedule.EMPTY,
                today.minusDays(2)
            )
        )
    }

    @Test
    fun missedExerciseDayBreaksTheStreakAndTheNextCompletedDayStartsAtOne() {
        val records = listOf(
            completedExercise(today.minusDays(3)),
            completed(today.minusDays(2)),
            completedExercise(today.minusDays(1))
        )

        assertEquals(
            1,
            StreakCalculator.currentStreak(
                records,
                goal,
                today,
                historyStart,
                WeeklySchedule.EMPTY,
                today.minusDays(4)
            )
        )
    }

    @Test
    fun trackingGapStillBreaksTheStreakUnderTheNewRule() {
        val records = listOf(
            completedExercise(today.minusDays(2)),
            record(today.minusDays(1), 100, TrackingStatus.PARTIAL)
        )

        assertEquals(
            0,
            StreakCalculator.currentStreak(
                records,
                goal,
                today,
                historyStart,
                WeeklySchedule.EMPTY,
                today.minusDays(3)
            )
        )
    }

    @Test
    fun goalMeetingFutureDatesDoNotIncreaseTheLongestStreak() {
        val records = listOf(
            completedExercise(today.minusDays(1)),
            completedExercise(today.plusDays(1)),
            completedExercise(today.plusDays(2))
        )

        assertEquals(
            1,
            StreakCalculator.longestStreak(
                records,
                goal,
                today,
                historyStart,
                WeeklySchedule.EMPTY,
                today.minusDays(2)
            )
        )
    }

    @Test
    fun untrackedLegacyHistoryKeepsItsOriginalStreak() {
        val records = listOf(
            completed(today.minusDays(2)),
            completed(today.minusDays(1))
        )

        assertEquals(
            2,
            StreakCalculator.currentStreak(
                records,
                goal,
                today,
                historyStart,
                WeeklySchedule.EMPTY,
                today
            )
        )
        assertEquals(
            2,
            StreakCalculator.longestStreak(
                records,
                goal,
                today,
                historyStart,
                WeeklySchedule.EMPTY,
                today
            )
        )
    }
}
