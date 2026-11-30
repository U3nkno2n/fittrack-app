package com.fittrack.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutPlanEditorTest {
    private val plan = WorkoutPlanDefinition(
        name = "My plan",
        description = "A plan",
        durationWeeks = 8,
        days = listOf(
            PlanDayDefinition(
                dayOfWeek = 1,
                name = "Push and Core",
                type = DayType.EXERCISE,
                exercises = listOf(
                    PlanExerciseDefinition(
                        id = "push-ups",
                        name = "Push-ups",
                        target = ExerciseTarget(sets = 3, repetitions = 12),
                        position = 0
                    ),
                    PlanExerciseDefinition(
                        id = "plank",
                        name = "Plank",
                        target = ExerciseTarget(sets = 3, durationSeconds = 40),
                        position = 1
                    )
                )
            )
        ) + (2..7).map { day ->
            PlanDayDefinition(
                dayOfWeek = day,
                name = if (day == 7) "Rest" else "Recovery",
                type = DayType.REST,
                exercises = emptyList()
            )
        }
    )

    @Test
    fun addingAnExerciseAppendsItToTheDay() {
        val updated = WorkoutPlanEditor.addExercise(
            plan,
            1,
            PlanExerciseDefinition(id = "dips", name = "Dips", target = ExerciseTarget(sets = 3, repetitions = 8))
        )

        val exercises = updated.dayFor(1)!!.exercises
        assertEquals(3, exercises.size)
        assertEquals("dips", exercises.last().id)
        assertEquals(2, exercises.last().position)
    }

    @Test
    fun removingAnExerciseRenumbersTheRemainingOnes() {
        val updated = WorkoutPlanEditor.removeExercise(plan, 1, "push-ups")

        val exercises = updated.dayFor(1)!!.exercises
        assertEquals(1, exercises.size)
        assertEquals("plank", exercises.first().id)
        assertEquals(0, exercises.first().position)
    }

    @Test
    fun updatingAnExerciseKeepsTheOtherOnes() {
        val updated = WorkoutPlanEditor.updateExercise(plan, 1, "plank") { exercise ->
            exercise.copy(target = ExerciseTarget(sets = 3, durationSeconds = 60))
        }

        assertEquals(60, updated.dayFor(1)!!.exercises[1].target.durationSeconds)
        assertEquals(12, updated.dayFor(1)!!.exercises[0].target.repetitions)
    }

    @Test
    fun anExerciseCanBeMovedToAnotherDay() {
        val updated = WorkoutPlanEditor.moveExercise(plan, 1, 3, "plank", 0)

        assertEquals(1, updated.dayFor(1)!!.exercises.size)
        assertEquals("push-ups", updated.dayFor(1)!!.exercises.single().id)
        assertEquals("plank", updated.dayFor(3)!!.exercises.single().id)
        assertEquals(DayType.EXERCISE, updated.dayFor(3)!!.type)
    }

    @Test
    fun anExerciseCanBeReorderedInsideItsDay() {
        val updated = WorkoutPlanEditor.reorderExercise(plan, 1, "plank", -1)

        val exercises = updated.dayFor(1)!!.exercises
        assertEquals("plank", exercises[0].id)
        assertEquals("push-ups", exercises[1].id)
        assertEquals(0, exercises[0].position)
        assertEquals(1, exercises[1].position)
    }

    @Test
    fun reorderingKeepsTheOrderWhenTheMoveIsOutOfBounds() {
        val updated = WorkoutPlanEditor.reorderExercise(plan, 1, "push-ups", -1)
        assertEquals("push-ups", updated.dayFor(1)!!.exercises[0].id)
    }

    @Test
    fun aWorkoutDayBecomesARestDayAndLosesItsExercises() {
        val updated = WorkoutPlanEditor.setDayType(plan, 1, DayType.REST)

        assertEquals(DayType.REST, updated.dayFor(1)!!.type)
        assertTrue(updated.dayFor(1)!!.exercises.isEmpty())
    }

    @Test
    fun aRestDayBecomesAWorkoutDay() {
        val updated = WorkoutPlanEditor.setDayType(plan, 7, DayType.EXERCISE)

        assertEquals(DayType.EXERCISE, updated.dayFor(7)!!.type)
        assertTrue(updated.dayFor(7)!!.exercises.isEmpty())
    }

    @Test
    fun aDayCanBeAdded() {
        val incomplete = plan.copy(days = plan.days.filterNot { it.dayOfWeek == 3 })

        val added = WorkoutPlanEditor.addDay(incomplete, 3)

        assertNotNull(added.dayFor(3))
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), added.days.map { it.dayOfWeek })
    }

    @Test
    fun addingTheSameDayTwiceChangesNothing() {
        val added = WorkoutPlanEditor.addDay(plan, 1)
        assertEquals(7, added.days.size)
    }

    @Test
    fun theProgrammeDurationIsKeptInsideTheAllowedRange() {
        assertEquals(1, WorkoutPlanEditor.setProgrammeDuration(plan, 0).durationWeeks)
        assertEquals(
            WorkoutPlanJson.MAX_DURATION_WEEKS,
            WorkoutPlanEditor.setProgrammeDuration(plan, 999).durationWeeks
        )
    }

    @Test
    fun progressionStepsAreSortedAndCanBeRemoved() {
        val withStep = WorkoutPlanEditor.addProgressionStep(
            plan,
            1,
            "push-ups",
            ProgressionStep(5, 8, ExerciseTarget(sets = 4, repetitions = 12))
        )
        val withEarlier = WorkoutPlanEditor.addProgressionStep(
            withStep,
            1,
            "push-ups",
            ProgressionStep(1, 2, ExerciseTarget(sets = 3, repetitions = 10))
        )

        val steps = withEarlier.dayFor(1)!!.exercises[0].progression
        assertEquals(2, steps.size)
        assertEquals(1, steps.first().fromWeek)

        val removed = WorkoutPlanEditor.removeProgressionStep(withEarlier, 1, "push-ups", 1)
        assertEquals(1, removed.dayFor(1)!!.exercises[0].progression.size)
        assertEquals(5, removed.dayFor(1)!!.exercises[0].progression.first().fromWeek)
    }

    @Test
    fun aValidPlanHasNoValidationErrors() {
        assertTrue(WorkoutPlanEditor.validate(plan).isEmpty())
    }

    @Test
    fun aPlanWithoutEveryWeekdayIsRejected() {
        val incomplete = plan.copy(days = plan.days.filterNot { it.dayOfWeek == 3 })

        val errors = WorkoutPlanEditor.validate(incomplete)

        assertTrue(errors.any { it.contains("all seven weekdays") && it.contains("Wednesday") })
    }

    @Test
    fun aPlanWithoutANameIsRejected() {
        val errors = WorkoutPlanEditor.validate(WorkoutPlanEditor.setPlanName(plan, "  "))
        assertTrue(errors.any { it.contains("needs a name") })
    }

    @Test
    fun aPlanWithoutAWorkoutDayIsRejected() {
        val restOnly = WorkoutPlanEditor.setDayType(plan, 1, DayType.REST)
        val errors = WorkoutPlanEditor.validate(restOnly)
        assertTrue(errors.any { it.contains("at least one workout day") })
    }

    @Test
    fun aWorkoutDayWithoutAnExerciseIsRejected() {
        val empty = plan.copy(
            days = plan.days.map { day ->
                if (day.dayOfWeek == 1) day.copy(exercises = emptyList()) else day
            }
        )
        val errors = WorkoutPlanEditor.validate(empty)
        assertTrue(errors.any { it.contains("workout day without an exercise") })
    }

    @Test
    fun aRestDayWithExercisesIsRejected() {
        val invalid = plan.copy(
            days = plan.days.map { day ->
                if (day.dayOfWeek == 7) {
                    day.copy(
                        exercises = listOf(
                            PlanExerciseDefinition(
                                id = "x",
                                name = "X",
                                target = ExerciseTarget(sets = 1, repetitions = 1)
                            )
                        )
                    )
                } else {
                    day
                }
            }
        )
        val errors = WorkoutPlanEditor.validate(invalid)
        assertTrue(errors.any { it.contains("rest day but still lists exercises") })
    }

    @Test
    fun anExerciseWithoutATargetIsRejected() {
        val invalid = WorkoutPlanEditor.updateExercise(plan, 1, "plank") { it.copy(target = ExerciseTarget.EMPTY) }
        val errors = WorkoutPlanEditor.validate(invalid)
        assertTrue(errors.any { it.contains("has no target") })
    }

    @Test
    fun theSameExerciseIdTwiceInOneDayIsRejected() {
        val invalid = plan.copy(
            days = plan.days.map { day ->
                if (day.dayOfWeek == 1) {
                    day.copy(
                        exercises = day.exercises + PlanExerciseDefinition(
                            id = "push-ups",
                            name = "Push-ups again",
                            target = ExerciseTarget(sets = 3, repetitions = 8),
                            position = 2
                        )
                    )
                } else {
                    day
                }
            }
        )
        val errors = WorkoutPlanEditor.validate(invalid)
        assertTrue(errors.any { it.contains("uses the exercise id 'push-ups' twice") })
    }

    @Test
    fun overlappingProgressionStepsAreRejected() {
        val invalid = WorkoutPlanEditor.addProgressionStep(
            plan,
            1,
            "push-ups",
            ProgressionStep(3, 6, ExerciseTarget(sets = 4, repetitions = 12))
        )
        val invalid2 = WorkoutPlanEditor.addProgressionStep(
            invalid,
            1,
            "push-ups",
            ProgressionStep(5, 8, ExerciseTarget(sets = 4, repetitions = 15))
        )
        val errors = WorkoutPlanEditor.validate(invalid2)
        assertTrue(errors.any { it.contains("overlapping progression steps") })
    }

    @Test
    fun aProgressionStepOutsideTheProgrammeIsRejected() {
        val invalid = WorkoutPlanEditor.addProgressionStep(
            plan,
            1,
            "push-ups",
            ProgressionStep(9, 12, ExerciseTarget(sets = 4, repetitions = 12))
        )
        val errors = WorkoutPlanEditor.validate(invalid)
        assertTrue(errors.any { it.contains("outside the programme length") })
    }

    @Test
    fun aSuggestedExerciseIdIsReadableAndUnique() {
        assertEquals("push-ups", WorkoutPlanEditor.suggestedExerciseId("Push Ups", emptySet()))
        assertEquals("push-ups-2", WorkoutPlanEditor.suggestedExerciseId("Push Ups", setOf("push-ups")))
        assertEquals("push-ups-3", WorkoutPlanEditor.suggestedExerciseId("Push Ups", setOf("push-ups", "push-ups-2")))
        assertEquals("exercise", WorkoutPlanEditor.suggestedExerciseId("***", emptySet()))
    }

    @Test
    fun theEditorNeverMutatesTheOriginalPlan() {
        WorkoutPlanEditor.addExercise(
            plan,
            1,
            PlanExerciseDefinition(id = "dips", name = "Dips", target = ExerciseTarget(sets = 3, repetitions = 8))
        )
        assertEquals(2, plan.dayFor(1)!!.exercises.size)
        assertFalse(plan.dayFor(1)!!.exercises.any { it.id == "dips" })
    }
}
