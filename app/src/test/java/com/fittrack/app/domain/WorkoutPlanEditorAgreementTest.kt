package com.fittrack.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The editor and the plan document have to agree.
 *
 * A plan that the editor accepts is written as a document that the parser accepts, and a plan
 * that the parser refuses is a plan that the editor refuses to save. The two routes share their
 * rules, so they can never drift apart.
 */
class WorkoutPlanEditorAgreementTest {

    /**
     * A plan that describes every weekday.
     *
     * The days of the test are the interesting ones, every other weekday is a rest day, so the
     * plan is complete and only the tested rule can make it invalid.
     */
    private fun definition(
        name: String = "Test plan",
        durationWeeks: Int = 4,
        days: List<PlanDayDefinition> = listOf(workoutDay())
    ) = WorkoutPlanDefinition(
        name = name,
        description = "A plan for the test.",
        durationWeeks = durationWeeks,
        days = days + (1..7)
            .filter { dayOfWeek -> days.none { it.dayOfWeek == dayOfWeek } }
            .map { dayOfWeek ->
                PlanDayDefinition(
                    dayOfWeek = dayOfWeek,
                    name = "Rest",
                    type = DayType.REST,
                    exercises = emptyList()
                )
            }
    )

    private fun workoutDay(
        dayOfWeek: Int = 1,
        exercises: List<PlanExerciseDefinition> = listOf(pushUps())
    ) = PlanDayDefinition(
        dayOfWeek = dayOfWeek,
        name = "Push",
        type = DayType.EXERCISE,
        exercises = exercises
    )

    private fun pushUps(
        id: String = "push-ups",
        name: String = "Push-ups",
        target: ExerciseTarget = ExerciseTarget(sets = 3, repetitions = 10)
    ) = PlanExerciseDefinition(
        id = id,
        name = name,
        target = target,
        position = 0
    )

    private fun parserAccepts(definition: WorkoutPlanDefinition): Boolean =
        WorkoutPlanJson.parse(WorkoutPlanJson.canonicalJson(definition)) is WorkoutPlanParseResult.Valid

    @Test
    fun aPlanThatTheEditorAcceptsIsWrittenAsADocumentThatTheParserAccepts() {
        val definition = definition()

        assertTrue(WorkoutPlanEditor.validate(definition).isEmpty())
        assertTrue(parserAccepts(definition))
    }

    @Test
    fun aPlanThatTheParserRefusesIsRefusedByTheEditor() {
        val definition = definition(
            days = listOf(workoutDay(exercises = listOf(pushUps(id = "Push Ups"))))
        )

        assertFalse(WorkoutPlanEditor.validate(definition).isEmpty())
        assertFalse(parserAccepts(definition))
    }

    @Test
    fun anExerciseThatCountsRepetitionsAndHoldsADurationIsRefusedByBothRoutes() {
        val definition = definition(
            days = listOf(
                workoutDay(
                    exercises = listOf(
                        pushUps(
                            target = ExerciseTarget(sets = 3, repetitions = 10, durationSeconds = 30)
                        )
                    )
                )
            )
        )

        val errors = WorkoutPlanEditor.validate(definition)

        assertTrue(errors.any { it.contains("repetitions") })
        assertFalse(parserAccepts(definition))
    }

    @Test
    fun aWorkoutDayWithoutAnExerciseIsRefusedByBothRoutes() {
        val definition = definition(days = listOf(workoutDay(exercises = emptyList())))

        assertFalse(WorkoutPlanEditor.validate(definition).isEmpty())
        assertFalse(parserAccepts(definition))
    }

    @Test
    fun aRestDayWithAnExerciseIsRefusedByBothRoutes() {
        val definition = definition(
            days = listOf(
                PlanDayDefinition(
                    dayOfWeek = 1,
                    name = "Rest",
                    type = DayType.REST,
                    exercises = listOf(pushUps())
                )
            )
        )

        assertFalse(WorkoutPlanEditor.validate(definition).isEmpty())
        assertFalse(parserAccepts(definition))
    }

    @Test
    fun aPlanWithoutAWorkoutDayIsRefusedByBothRoutes() {
        val definition = definition(
            days = listOf(
                PlanDayDefinition(
                    dayOfWeek = 1,
                    name = "Rest",
                    type = DayType.REST,
                    exercises = emptyList()
                )
            )
        )

        assertFalse(WorkoutPlanEditor.validate(definition).isEmpty())
        assertFalse(parserAccepts(definition))
    }

    @Test
    fun aBlankPlanNameIsRefusedByBothRoutes() {
        val definition = definition(name = "   ")

        assertFalse(WorkoutPlanEditor.validate(definition).isEmpty())
        assertFalse(parserAccepts(definition))
    }

    @Test
    fun aProgressionStepOutsideTheProgrammeIsRefusedByBothRoutes() {
        val definition = definition(
            durationWeeks = 2,
            days = listOf(
                workoutDay(
                    exercises = listOf(
                        pushUps().copy(
                            progression = listOf(
                                ProgressionStep(
                                    fromWeek = 1,
                                    toWeek = 5,
                                    target = ExerciseTarget(sets = 4)
                                )
                            )
                        )
                    )
                )
            )
        )

        assertFalse(WorkoutPlanEditor.validate(definition).isEmpty())
        assertFalse(parserAccepts(definition))
    }

    @Test
    fun anExerciseTargetIsNeverEmptyAfterItWasWritten() {
        val definition = definition(
            days = listOf(
                workoutDay(
                    exercises = listOf(
                        pushUps(target = ExerciseTarget.of(sets = 3, repetitions = 10))
                    )
                )
            )
        )

        val target = definition.days.first().exercises.first().target

        assertFalse(target.isEmpty())
        assertFalse(target.mixesTargets)
        assertEquals(10, target.repetitions)
        assertEquals(null, target.durationSeconds)
    }
}
