package com.fittrack.app.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Sunday rules of FitTrack.
 *
 * The built-in programme keeps its Sunday full rest day, while a custom plan decides on its own
 * which of its days carry exercises. A custom plan may therefore prescribe Sunday exercises and
 * may prescribe a Sunday rest day.
 */
class WorkoutPlanSundayTest {
    private val today = LocalDate.of(2026, 11, 25)
    private val sunday = LocalDate.of(2026, 11, 29)

    private fun version(effectiveStart: LocalDate = today) = PlanVersion(
        versionId = "v1",
        planId = "plan-1",
        versionNumber = 1,
        name = "Custom plan",
        description = null,
        durationWeeks = 4,
        effectiveStart = effectiveStart,
        effectiveEnd = null,
        source = "IMPORT",
        createdAt = 0L
    )

    private fun day(
        type: DayType,
        name: String = "Sunday",
        exercises: List<PlanExercise> = emptyList()
    ) = PlanDay(
        dayId = "v1-7",
        versionId = "v1",
        dayOfWeek = 7,
        name = name,
        type = type,
        position = 7,
        exercises = exercises
    )

    private fun exercise(id: String = "long-walk") = PlanExercise(
        exerciseId = id,
        dayId = "v1-7",
        versionId = "v1",
        name = "Long walk",
        description = null,
        restSeconds = null,
        target = ExerciseTarget(sets = 1, durationSeconds = 1_500),
        position = 0
    )

    private fun resolverWith(day: PlanDay) = WorkoutPlanResolver(
        catalogue = WorkoutPlanCatalogue(
            versions = listOf(version()),
            days = listOf(day)
        ),
        today = today
    )

    @Test
    fun theBuiltInProgrammeKeepsSundayAsAFullRestDay() {
        val plan = LegacyDayPlanResolver().resolve(sunday, null)

        assertEquals(DayType.REST, plan.dayType)
        assertEquals("Full Rest", plan.focus)
        assertTrue(plan.exercises.isEmpty())
    }

    @Test
    fun aDateWithoutAStoredPlanKeepsTheSundayRestOfTheBuiltInProgramme() {
        val resolver = WorkoutPlanResolver(WorkoutPlanCatalogue(), today = today)

        val plan = resolver.resolve(sunday, null)

        assertEquals(DayType.REST, plan.dayType)
        assertEquals("Full Rest", plan.focus)
    }

    @Test
    fun aCustomPlanMayPrescribeSundayExercises() {
        val resolver = resolverWith(day(DayType.EXERCISE, exercises = listOf(exercise())))

        val plan = resolver.resolve(sunday, null)

        assertEquals(DayType.EXERCISE, plan.dayType)
        assertEquals(1, plan.exercises.size)
        assertEquals("Long walk", plan.exercises.first().name)
    }

    @Test
    fun aCustomPlanMayPrescribeASundayRestDay() {
        val resolver = resolverWith(day(DayType.REST, name = "Rest"))

        val plan = resolver.resolve(sunday, null)

        assertEquals(DayType.REST, plan.dayType)
        assertTrue(plan.exercises.isEmpty())
    }

    /**
     * A version that was stored before the rule that every plan defines all seven weekdays
     * keeps the rest day that it always had. The app reports the missing weekday instead of
     * hiding it, and a plan that is imported or saved from now on can never be incomplete.
     */
    @Test
    fun aWeekdayThatALegacyVersionDoesNotDefineStaysARestDay() {
        val resolver = resolverWith(day(DayType.EXERCISE, exercises = listOf(exercise())))

        val plan = resolver.resolve(LocalDate.of(2026, 11, 28), null)

        assertEquals(DayType.REST, plan.dayType)
        assertTrue(plan.exercises.isEmpty())
        assertEquals(
            listOf(1, 2, 3, 4, 5, 6),
            resolver.missingWeekdays(version())
        )
    }

    @Test
    fun theBuiltInProgrammeDefinitionKeepsSundayAsARestDay() {
        val definition = BodyweightWorkoutSchedule.asDefinition()

        val sundayDay = definition.dayFor(7)
        assertEquals(DayType.REST, sundayDay?.type)
        assertTrue(sundayDay?.exercises?.isEmpty() == true)
    }

    @Test
    fun theBuiltInProgrammeDefinitionIsAValidPlanDocument() {
        val definition = BodyweightWorkoutSchedule.asDefinition()

        assertTrue(WorkoutPlanEditor.validate(definition).isEmpty())
        assertTrue(WorkoutPlanJson.parse(WorkoutPlanJson.canonicalJson(definition)) is WorkoutPlanParseResult.Valid)
    }

    @Test
    fun theLegacyScheduleKeepsTheWeekdayThatWasStored() {
        val schedule = WeeklySchedule.EMPTY
            .withType(7, DayType.EXERCISE)
            .withType(1, DayType.EXERCISE)

        assertEquals(DayType.EXERCISE, schedule.typeFor(7))
        assertEquals(DayType.EXERCISE, schedule.typeFor(1))
    }
}
