package com.fittrack.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeeklyScheduleTest {
    private val monday = LocalDate.of(2026, 11, 23)

    @Test
    fun emptyScheduleHasNoImplicitSelections() {
        assertEquals(0, WeeklySchedule.EMPTY.byDayOfWeek.size)
        assertFalse(WeeklySchedule.EMPTY.isComplete)
    }

    @Test
    fun scheduleIsOnlyCompleteWhenAllSevenDaysHaveAnExplicitChoice() {
        var schedule = WeeklySchedule.EMPTY
        assertFalse(schedule.isComplete)
        DayOfWeek.entries.forEachIndexed { index, day ->
            schedule = schedule.withType(day.value, DayType.EXERCISE)
            if (index < 6) assertFalse(schedule.isComplete)
        }
        assertTrue(schedule.isComplete)
        assertEquals(7, schedule.byDayOfWeek.size)
    }

    @Test
    fun scheduleSupportsExerciseAndRestForEveryWeekday() {
        val schedule = WeeklySchedule.EMPTY
            .withType(1, DayType.REST)
            .withType(2, DayType.EXERCISE)
            .withType(3, DayType.REST)
            .withType(4, DayType.EXERCISE)
            .withType(5, DayType.REST)
            .withType(6, DayType.EXERCISE)
            .withType(7, DayType.REST)
        assertEquals(DayType.REST, schedule.typeFor(1))
        assertEquals(DayType.EXERCISE, schedule.typeFor(2))
        assertEquals(DayType.REST, schedule.typeFor(3))
        assertEquals(DayType.EXERCISE, schedule.typeFor(4))
        assertEquals(DayType.REST, schedule.typeFor(5))
        assertEquals(DayType.EXERCISE, schedule.typeFor(6))
        assertEquals(DayType.REST, schedule.typeFor(7))
    }

    @Test
    fun noWeekdayOfTheScheduleIsForcedToARestDay() {
        val schedule = WeeklySchedule.EMPTY.withType(7, DayType.EXERCISE)

        assertEquals(DayType.EXERCISE, schedule.typeFor(7))
        assertEquals(DayType.EXERCISE, schedule.effectiveType(LocalDate.of(2026, 11, 22)))
        assertEquals(DayType.EXERCISE, schedule.byDayOfWeek.getValue(7))
    }

    @Test
    fun aScheduleStoredBeforeTheRuleReadsTheStoredWeekday() {
        val stored = WeeklySchedule.fromMap((1..7).associateWith { DayType.EXERCISE })

        assertEquals(DayType.EXERCISE, stored.typeFor(7))
    }

    @Test
    fun historicalOverrideWinsOverTheWeeklyPattern() {
        val schedule = WeeklySchedule.EMPTY.withType(monday.dayOfWeek.value, DayType.EXERCISE)
        assertEquals(DayType.EXERCISE, schedule.effectiveType(monday, null))
        assertEquals(DayType.REST, schedule.effectiveType(monday, DayType.REST))
    }

    @Test
    fun restClassificationCompletesWithTheGoalWithoutExerciseCheckoffs() {
        val schedule = WeeklySchedule.EMPTY.withType(monday.dayOfWeek.value, DayType.REST)
        val record = DayRecord(monday, 8_000, TrackingStatus.OK)
        val status = StatusDerivation.statusOf(
            record = record,
            goal = 8_000,
            today = monday,
            historyStart = monday.minusDays(1),
            schedule = schedule,
            exerciseTrackingStart = monday
        )
        assertEquals(DayType.REST, schedule.effectiveType(monday))
        assertEquals(DayStatus.COMPLETED, status)
    }

    @Test
    fun exerciseClassificationRequiresTheWorkoutAfterTrackingStarts() {
        val schedule = WeeklySchedule.EMPTY.withType(monday.dayOfWeek.value, DayType.EXERCISE)
        val record = DayRecord(monday, 8_000, TrackingStatus.OK)
        val status = StatusDerivation.statusOf(
            record = record,
            goal = 8_000,
            today = monday,
            historyStart = monday.minusDays(1),
            schedule = schedule,
            exerciseTrackingStart = monday
        )
        assertEquals(DayType.EXERCISE, schedule.effectiveType(monday))
        assertEquals(DayStatus.PENDING, status)
    }
}
