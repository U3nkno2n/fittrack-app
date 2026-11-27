package com.fittrack.app.ui

import com.fittrack.app.domain.BodyweightWorkoutSchedule
import com.fittrack.app.domain.DayRecord
import com.fittrack.app.domain.DayStatus
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseCompletion
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekPlanTest {
    private val wednesday = LocalDate.of(2026, 11, 25)
    private val goal = 10_000

    @Test
    fun theWeekStartsOnMondayAndHoldsSevenDays() {
        val days = WeekPlan.daysOfWeek(wednesday)
        assertEquals(7, days.size)
        assertEquals(LocalDate.of(2026, 11, 23), days.first())
        assertEquals(LocalDate.of(2026, 11, 29), days.last())
    }

    @Test
    fun daysWithoutRecordsShowZeroSteps() {
        val week = WeekPlan.build(wednesday, goal, WeeklySchedule.EMPTY, null, emptyList())
        assertTrue(week.all { it.steps == 0 })
        assertNull(week.first().trackingStatus)
        assertFalse(week.first().hasActivityRecord)
    }

    @Test
    fun aCompletedDayIsReported() {
        val week = WeekPlan.build(
            today = wednesday,
            goal = goal,
            schedule = WeeklySchedule.EMPTY,
            historyStart = wednesday.minusDays(7),
            records = listOf(DayRecord(wednesday, goal, TrackingStatus.OK))
        )
        val today = week.first { it.isToday }
        assertEquals(DayStatus.COMPLETED, today.status)
        assertEquals(goal, today.steps)
        assertTrue(today.hasActivityRecord)
    }

    @Test
    fun aTrackingGapIsReported() {
        val week = WeekPlan.build(
            today = wednesday,
            goal = goal,
            schedule = WeeklySchedule.EMPTY,
            historyStart = wednesday.minusDays(7),
            records = listOf(DayRecord(wednesday.minusDays(1), 100, TrackingStatus.PARTIAL))
        )
        val yesterday = week.first { it.date == wednesday.minusDays(1) }
        assertEquals(DayStatus.TRACKING_GAP, yesterday.status)
        assertEquals(TrackingStatus.PARTIAL, yesterday.trackingStatus)
    }

    @Test
    fun futureDaysAreUpcoming() {
        val week = WeekPlan.build(
            today = wednesday,
            goal = goal,
            schedule = WeeklySchedule.EMPTY,
            historyStart = wednesday.minusDays(7),
            records = emptyList()
        )
        val thursday = week.first { it.date == wednesday.plusDays(1) }
        assertEquals(DayStatus.FUTURE, thursday.status)
    }

    @Test
    fun daysBeforeTheHistoryStartHaveNoHistory() {
        val week = WeekPlan.build(
            today = wednesday,
            goal = goal,
            schedule = WeeklySchedule.EMPTY,
            historyStart = wednesday,
            records = emptyList()
        )
        val monday = week.first()
        assertEquals(DayStatus.OUTSIDE_HISTORY, monday.status)
    }

    @Test
    fun anOverrideChangesTheClassification() {
        val schedule = WeeklySchedule.EMPTY.withType(wednesday.dayOfWeek.value, DayType.EXERCISE)
        val week = WeekPlan.build(
            today = wednesday,
            goal = goal,
            schedule = schedule,
            historyStart = wednesday.minusDays(7),
            records = listOf(DayRecord(wednesday, 10, TrackingStatus.OK, DayType.REST))
        )
        val today = week.first { it.isToday }
        assertEquals(DayType.REST, today.dayType)
        assertTrue(today.hasOverride)
    }

    @Test
    fun withoutAnOverrideTheScheduleApplies() {
        val schedule = WeeklySchedule.EMPTY.withType(wednesday.dayOfWeek.value, DayType.REST)
        val week = WeekPlan.build(
            today = wednesday,
            goal = goal,
            schedule = schedule,
            historyStart = wednesday.minusDays(7),
            records = listOf(DayRecord(wednesday, 10, TrackingStatus.OK, dayTypeOverride = null))
        )
        val today = week.first { it.isToday }
        assertEquals(DayType.REST, today.dayType)
        assertFalse(today.hasOverride)
    }

    @Test
    fun pastExerciseDayWithAnIncompleteWorkoutIsMissed() {
        val monday = wednesday.minusDays(2)
        val week = WeekPlan.build(
            today = wednesday,
            goal = goal,
            schedule = WeeklySchedule.EMPTY,
            historyStart = wednesday.minusDays(7),
            records = listOf(DayRecord(monday, goal, TrackingStatus.OK)),
            exerciseTrackingStart = monday
        )

        assertEquals(DayStatus.MISSED, week.first { it.date == monday }.status)
    }

    @Test
    fun pastExerciseDayWithEveryExerciseIsCompleted() {
        val monday = wednesday.minusDays(2)
        val exercises = BodyweightWorkoutSchedule.forDay(monday.dayOfWeek).exercises
        val completion = ExerciseCompletion(exercises.associate { it.id to true })
        val week = WeekPlan.build(
            today = wednesday,
            goal = goal,
            schedule = WeeklySchedule.EMPTY,
            historyStart = wednesday.minusDays(7),
            records = listOf(
                DayRecord(
                    date = monday,
                    steps = goal,
                    trackingStatus = TrackingStatus.OK,
                    exerciseCompletion = completion
                )
            ),
            exerciseTrackingStart = monday
        )

        assertEquals(DayStatus.COMPLETED, week.first { it.date == monday }.status)
    }

    @Test
    fun untrackedLegacyExerciseDayRetainsStepOnlyCompletion() {
        val monday = wednesday.minusDays(2)
        val week = WeekPlan.build(
            today = wednesday,
            goal = goal,
            schedule = WeeklySchedule.EMPTY,
            historyStart = wednesday.minusDays(7),
            records = listOf(DayRecord(monday, goal, TrackingStatus.OK)),
            exerciseTrackingStart = wednesday
        )

        assertEquals(DayStatus.COMPLETED, week.first { it.date == monday }.status)
    }

    @Test
    fun sundayRemainsRestEvenWhenTheScheduleSaysExercise() {
        val sunday = wednesday.plusDays(4)
        val week = WeekPlan.build(
            today = wednesday,
            goal = goal,
            schedule = WeeklySchedule.EMPTY.withType(sunday.dayOfWeek.value, DayType.EXERCISE),
            historyStart = wednesday.minusDays(7),
            records = emptyList()
        )

        assertEquals(DayType.REST, week.first { it.date == sunday }.dayType)
    }
}
