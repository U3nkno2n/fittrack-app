package com.fittrack.app.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseActivityTest {
    private val today = LocalDate.of(2026, 11, 25)

    private val monday = LocalDate.of(2026, 11, 23)
    private val tuesday = LocalDate.of(2026, 11, 24)
    private val wednesday = LocalDate.of(2026, 11, 25)

    private val resolver = object : DayPlanResolver {
        override fun resolve(date: LocalDate, dayTypeOverride: DayType?): WorkoutPlan = when (date.dayOfWeek.value) {
            1 -> WorkoutPlan(
                dayType = DayType.EXERCISE,
                focus = "Push and Core",
                exercises = listOf(
                    WorkoutExercise("Push-ups", ExercisePrescription.Repetitions(3, 12), id = "push-ups"),
                    WorkoutExercise("Plank", ExercisePrescription.Duration(3, WorkoutDuration(40, WorkoutTimeUnit.SECONDS)), id = "plank"),
                    WorkoutExercise("Dead bugs", ExercisePrescription.Repetitions(3, 12), id = "dead-bugs")
                )
            )
            2 -> WorkoutPlan(
                dayType = DayType.EXERCISE,
                focus = "Pull and Core",
                exercises = listOf(
                    WorkoutExercise("Rows", ExercisePrescription.Repetitions(3, 12), id = "rows"),
                    WorkoutExercise("Superman", ExercisePrescription.Repetitions(3, 12), id = "superman")
                )
            )
            else -> WorkoutPlan(DayType.REST, "Rest", emptyList())
        }
    }

    private fun completion(vararg done: String) = ExerciseCompletion(done.associateWith { true })

    private fun record(date: LocalDate, completion: ExerciseCompletion = ExerciseCompletion.EMPTY) = DayRecord(
        date = date,
        steps = 5000,
        trackingStatus = TrackingStatus.OK,
        exerciseCompletion = completion
    )

    @Test
    fun aDayWithEveryExerciseDoneIsHigh() {
        val day = ExerciseActivityCalculator.activityOf(
            date = monday,
            today = today,
            resolver = resolver,
            completion = completion("push-ups", "plank", "dead-bugs"),
            record = record(monday),
            historyStart = null,
            exerciseTrackingStart = monday
        )

        assertEquals(ActivityLevel.HIGH, day.level)
        assertEquals(3, day.prescribed)
        assertEquals(3, day.completed)
    }

    @Test
    fun aDayWithMostExercisesDoneIsMedium() {
        val day = ExerciseActivityCalculator.activityOf(
            date = monday,
            today = today,
            resolver = resolver,
            completion = completion("push-ups", "plank"),
            record = record(monday),
            historyStart = null,
            exerciseTrackingStart = monday
        )

        assertEquals(ActivityLevel.MEDIUM, day.level)
    }

    @Test
    fun aDayWithFewExercisesDoneIsLow() {
        val day = ExerciseActivityCalculator.activityOf(
            date = monday,
            today = today,
            resolver = resolver,
            completion = completion("push-ups"),
            record = record(monday),
            historyStart = null,
            exerciseTrackingStart = monday
        )

        assertEquals(ActivityLevel.LOW, day.level)
    }

    @Test
    fun aWorkoutDayWithoutAnyExerciseDoneIsNone() {
        val day = ExerciseActivityCalculator.activityOf(
            date = monday,
            today = today,
            resolver = resolver,
            completion = ExerciseCompletion.EMPTY,
            record = record(monday),
            historyStart = null,
            exerciseTrackingStart = monday
        )

        assertEquals(ActivityLevel.NONE, day.level)
        assertEquals(3, day.prescribed)
        assertEquals(0, day.completed)
    }

    @Test
    fun aRestDayIsRestAndNotAMissedWorkout() {
        val day = ExerciseActivityCalculator.activityOf(
            date = LocalDate.of(2026, 11, 22),
            today = today,
            resolver = resolver,
            completion = ExerciseCompletion.EMPTY,
            record = record(LocalDate.of(2026, 11, 22)),
            historyStart = null,
            exerciseTrackingStart = LocalDate.of(2026, 11, 22)
        )

        assertEquals(ActivityLevel.REST, day.level)
    }

    @Test
    fun aDateBeforeTheHistoryStartIsUnknown() {
        val day = ExerciseActivityCalculator.activityOf(
            date = monday,
            today = today,
            resolver = resolver,
            completion = completion("push-ups"),
            record = record(monday),
            historyStart = tuesday,
            exerciseTrackingStart = monday
        )

        assertEquals(ActivityLevel.UNKNOWN, day.level)
    }

    @Test
    fun aDateAfterTodayIsUnknown() {
        val future = LocalDate.of(2026, 11, 26)
        val day = ExerciseActivityCalculator.activityOf(
            date = future,
            today = today,
            resolver = resolver,
            completion = ExerciseCompletion.EMPTY,
            record = null,
            historyStart = null,
            exerciseTrackingStart = monday
        )

        assertEquals(ActivityLevel.UNKNOWN, day.level)
    }

    @Test
    fun anUntrackedLegacyDayStaysUnknown() {
        val day = ExerciseActivityCalculator.activityOf(
            date = monday,
            today = today,
            resolver = resolver,
            completion = ExerciseCompletion.EMPTY,
            record = record(monday),
            historyStart = null,
            exerciseTrackingStart = tuesday
        )

        assertEquals(ActivityLevel.UNKNOWN, day.level)
    }

    @Test
    fun aLegacyDayWithARecordedExerciseIsCounted() {
        val day = ExerciseActivityCalculator.activityOf(
            date = monday,
            today = today,
            resolver = resolver,
            completion = completion("push-ups", "plank", "dead-bugs"),
            record = record(monday),
            historyStart = null,
            exerciseTrackingStart = tuesday
        )

        assertEquals(ActivityLevel.HIGH, day.level)
    }

    @Test
    fun theSummaryCountsTheCompletedWorkouts() {
        val summary = ExerciseActivityCalculator.calculate(
            today = today,
            resolver = resolver,
            completionByDate = mapOf(
                monday to completion("push-ups", "plank", "dead-bugs"),
                tuesday to completion("rows")
            ),
            recordsByDate = mapOf(
                monday to record(monday),
                tuesday to record(tuesday)
            ),
            historyStart = null,
            exerciseTrackingStart = monday,
            weeks = 4
        )

        assertEquals(1, summary.workoutsCompleted)
        assertEquals(2, summary.activeTrainingDays)
        assertEquals(5, summary.prescribedExercises)
        assertEquals(4, summary.completedExercises)
        assertEquals(80, summary.completionRate)
        assertEquals(1, summary.workoutsLast30Days)
        assertTrue(summary.hasData)
    }

    @Test
    fun anEmptyHistoryHasNoData() {
        val summary = ExerciseActivityCalculator.calculate(
            today = today,
            resolver = resolver,
            completionByDate = emptyMap(),
            recordsByDate = emptyMap(),
            historyStart = null,
            exerciseTrackingStart = monday,
            weeks = 4
        )

        assertFalse(summary.hasData)
        assertEquals(0, summary.completionRate)
    }

    @Test
    fun theChartCoversTheRequestedNumberOfWeeks() {
        val summary = ExerciseActivityCalculator.calculate(
            today = today,
            resolver = resolver,
            completionByDate = emptyMap(),
            recordsByDate = emptyMap(),
            historyStart = null,
            exerciseTrackingStart = monday,
            weeks = 26
        )

        assertEquals(26 * 7, summary.days.size)
        assertEquals(today, summary.end)
        assertEquals(today.minusWeeks(25), summary.start)
    }

    @Test
    fun theWeekColumnsStartOnMonday() {
        val summary = ExerciseActivityCalculator.calculate(
            today = today,
            resolver = resolver,
            completionByDate = emptyMap(),
            recordsByDate = emptyMap(),
            historyStart = null,
            exerciseTrackingStart = monday,
            weeks = 4
        )

        val columns = ExerciseActivityCalculator.weekColumns(summary.days)
        assertTrue(columns.size >= 4)
        assertEquals(7, columns[1].size)
        assertEquals(java.time.DayOfWeek.MONDAY, columns[1].first()!!.date.dayOfWeek)
        assertEquals(java.time.DayOfWeek.SUNDAY, columns[1].last()!!.date.dayOfWeek)
        assertTrue(columns.first().takeWhile { it == null }.isNotEmpty())
    }

    @Test
    fun theFirstDayOfWeekIsTheMondayOfThatWeek() {
        assertEquals(monday, ExerciseActivityCalculator.firstDayOfWeek(wednesday))
        assertEquals(monday, ExerciseActivityCalculator.firstDayOfWeek(monday))
    }

    @Test
    fun theRangeLabelShowsBothDates() {
        val label = ExerciseActivityCalculator.rangeLabel(monday, wednesday)
        assertTrue(label.contains("23 Nov 2026"))
        assertTrue(label.contains("25 Nov 2026"))
    }

    @Test
    fun selectingADateReturnsTheDayOfThatDate() {
        val summary = ExerciseActivityCalculator.calculate(
            today = today,
            resolver = resolver,
            completionByDate = mapOf(monday to completion("push-ups")),
            recordsByDate = mapOf(monday to record(monday)),
            historyStart = monday,
            exerciseTrackingStart = monday,
            weeks = 4
        )

        val selected = summary.days.first { it.date == monday }
        assertEquals(ActivityLevel.LOW, selected.level)
        assertEquals(1, selected.completed)
        assertEquals(3, selected.prescribed)
        assertEquals("Push and Core", selected.focus)
    }

    @Test
    fun aSelectedDayWithoutActivityIsStillPartOfTheChart() {
        val summary = ExerciseActivityCalculator.calculate(
            today = today,
            resolver = resolver,
            completionByDate = emptyMap(),
            recordsByDate = emptyMap(),
            historyStart = monday,
            exerciseTrackingStart = monday,
            weeks = 4
        )

        val selected = summary.days.first { it.date == tuesday }
        assertEquals(ActivityLevel.UNKNOWN, selected.level)
        assertEquals(0, selected.completed)
        assertTrue(summary.days.any { it.date == selected.date })
    }

    @Test
    fun theColumnsKeepEveryDateOfTheChart() {
        val summary = ExerciseActivityCalculator.calculate(
            today = today,
            resolver = resolver,
            completionByDate = emptyMap(),
            recordsByDate = emptyMap(),
            historyStart = null,
            exerciseTrackingStart = monday,
            weeks = 4
        )

        val dates = ExerciseActivityCalculator.weekColumns(summary.days)
            .flatten()
            .filterNotNull()
            .map { it.date }
        assertEquals(summary.days.map { it.date }, dates)
        assertEquals(summary.days.size, dates.size)
    }
}
