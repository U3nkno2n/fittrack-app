package com.fittrack.app.domain

import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleSelectionTest {
    @Test
    fun freshSelectionHasNoDayChosen() {
        val selection = ScheduleSelection()
        assertEquals(0, selection.selectedDays)
        assertFalse(selection.allDaysSelected)
    }

    @Test
    fun setupIsBlockedUntilEveryDayHasAnExplicitChoice() {
        var selection = ScheduleSelection()
        DayOfWeek.entries.dropLast(1).forEach { day ->
            selection = selection.select(day.value, DayType.EXERCISE)
            assertFalse("setup must stay blocked with ${selection.selectedDays} days chosen", selection.allDaysSelected)
        }
        selection = selection.select(DayOfWeek.entries.last().value, DayType.REST)
        assertTrue(selection.allDaysSelected)
        assertEquals(7, selection.selectedDays)
    }

    @Test
    fun changingADayReplacesItsEarlierChoice() {
        var selection = ScheduleSelection().select(1, DayType.EXERCISE)
        selection = selection.select(1, DayType.REST)
        assertEquals(1, selection.selectedDays)
        assertEquals(DayType.REST, selection.selections[1])
    }

    @Test
    fun selectionConvertsToTheSavedScheduleWithAllSevenDays() {
        var selection = ScheduleSelection()
        DayOfWeek.entries.forEach { day ->
            selection = selection.select(day.value, if (day.value % 2 == 0) DayType.REST else DayType.EXERCISE)
        }
        val schedule = selection.toSchedule()
        assertTrue(schedule.isComplete)
        assertEquals(7, schedule.byDayOfWeek.size)
        assertEquals(DayType.EXERCISE, schedule.typeFor(1))
        assertEquals(DayType.REST, schedule.typeFor(2))
    }

    @Test
    fun selectingExerciseForSundayStoresAFullRestDay() {
        val selection = ScheduleSelection().select(DayOfWeek.SUNDAY.value, DayType.EXERCISE)

        assertEquals(DayType.REST, selection.selections[DayOfWeek.SUNDAY.value])
        assertEquals(1, selection.selectedDays)
        assertEquals(DayType.REST, selection.toSchedule().typeFor(DayOfWeek.SUNDAY.value))
    }

    @Test
    fun existingSavedSelectionsAreKeptWhenSetupIsShownAgain() {
        val saved = ScheduleSelection()
            .select(1, DayType.REST)
            .select(2, DayType.EXERCISE)
            .select(3, DayType.REST)
            .select(4, DayType.EXERCISE)
            .select(5, DayType.REST)
            .select(6, DayType.EXERCISE)
            .select(7, DayType.REST)
        val reopened = ScheduleSelection(saved.toSchedule().byDayOfWeek)
        assertEquals(7, reopened.selectedDays)
        assertTrue(reopened.allDaysSelected)
        assertEquals(DayType.REST, reopened.selections[1])
        assertEquals(DayType.EXERCISE, reopened.selections[2])
    }
}
