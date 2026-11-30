package com.fittrack.app.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutPlanResolutionTest {
    private val today = LocalDate.of(2026, 11, 25)
    private val firstStart = LocalDate.of(2026, 11, 23)
    private val secondStart = LocalDate.of(2026, 11, 26)

    private fun version(
        versionId: String,
        planId: String = "plan-1",
        versionNumber: Int = 1,
        effectiveStart: LocalDate = firstStart,
        effectiveEnd: LocalDate? = null,
        durationWeeks: Int = 8,
        name: String = "Programme"
    ) = PlanVersion(
        versionId = versionId,
        planId = planId,
        versionNumber = versionNumber,
        name = name,
        description = null,
        durationWeeks = durationWeeks,
        effectiveStart = effectiveStart,
        effectiveEnd = effectiveEnd,
        source = "IMPORT",
        createdAt = 0L
    )

    private fun day(
        versionId: String,
        dayOfWeek: Int,
        type: DayType = DayType.EXERCISE,
        name: String = "Workout",
        exercises: List<PlanExercise> = emptyList()
    ) = PlanDay(
        dayId = "$versionId-$dayOfWeek",
        versionId = versionId,
        dayOfWeek = dayOfWeek,
        name = name,
        type = type,
        position = dayOfWeek,
        exercises = exercises
    )

    private fun exercise(
        versionId: String,
        id: String,
        name: String = id,
        target: ExerciseTarget = ExerciseTarget(sets = 3, repetitions = 12),
        progression: List<ProgressionStep> = emptyList()
    ) = PlanExercise(
        exerciseId = id,
        dayId = "$versionId-${1}",
        versionId = versionId,
        name = name,
        description = null,
        restSeconds = null,
        target = target,
        position = 0,
        progression = progression
    )

    private fun catalogue(
        versions: List<PlanVersion>,
        days: List<PlanDay>,
        snapshots: Map<LocalDate, WorkoutSnapshot> = emptyMap()
    ) = WorkoutPlanCatalogue(versions = versions, days = days, snapshots = snapshots)

    @Test
    fun aDateBeforeAnyVersionUsesTheBuiltInProgramme() {
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(version("v1", effectiveStart = firstStart)),
                days = listOf(day("v1", 1))
            ),
            today = today
        )

        val plan = resolver.resolve(LocalDate.of(2026, 11, 2), null)
        assertEquals(DayType.EXERCISE, plan.dayType)
        assertEquals(BodyweightWorkoutSchedule.forDay(java.time.DayOfWeek.MONDAY).focus, plan.focus)
    }

    @Test
    fun aDateInsideTheVersionUsesThatVersion() {
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(version("v1", effectiveStart = firstStart)),
                days = listOf(day("v1", 1, name = "Push and Core"))
            ),
            today = today
        )

        val plan = resolver.resolve(firstStart, null)
        assertEquals("Push and Core", plan.focus)
        assertEquals("v1", plan.versionId)
    }

    @Test
    fun aDateAfterTheVersionEndUsesTheNextVersion() {
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(
                    version("v1", effectiveStart = firstStart, effectiveEnd = LocalDate.of(2026, 11, 25)),
                    version("v2", versionNumber = 2, effectiveStart = LocalDate.of(2026, 11, 26))
                ),
                days = listOf(
                    day("v1", 3, name = "Old"),
                    day("v2", 4, name = "New")
                )
            ),
            today = today
        )

        assertEquals("Old", resolver.resolve(LocalDate.of(2026, 11, 25), null).focus)
        assertEquals("New", resolver.resolve(LocalDate.of(2026, 11, 26), null).focus)
    }

    @Test
    fun aWeekdayThatThePlanDoesNotDefineIsARestDay() {
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(version("v1", effectiveStart = firstStart)),
                days = listOf(day("v1", 1))
            ),
            today = today
        )

        val plan = resolver.resolve(LocalDate.of(2026, 11, 24), null)
        assertEquals(DayType.REST, plan.dayType)
        assertTrue(plan.exercises.isEmpty())
    }

    @Test
    fun theProgrammeWeekCountsFromTheFirstVersionOfThePlan() {
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(
                    version("v1", effectiveStart = LocalDate.of(2026, 11, 1)),
                    version("v2", versionNumber = 2, effectiveStart = LocalDate.of(2026, 11, 15))
                ),
                days = listOf(day("v1", 1), day("v2", 1))
            ),
            today = today
        )

        val first = resolver.versionFor(LocalDate.of(2026, 11, 15))!!
        assertEquals(3, resolver.programmeWeek(first, LocalDate.of(2026, 11, 15)))
        assertEquals(3, resolver.programmeWeek(first, LocalDate.of(2026, 11, 21)))
        assertEquals(4, resolver.programmeWeek(first, LocalDate.of(2026, 11, 22)))
    }

    @Test
    fun theProgrammeWeekNeverLeavesTheProgrammeLength() {
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(version("v1", effectiveStart = LocalDate.of(2026, 1, 1), durationWeeks = 4)),
                days = listOf(day("v1", 1))
            ),
            today = today
        )

        val stored = resolver.versionFor(LocalDate.of(2026, 11, 24))!!
        assertEquals(4, resolver.programmeWeek(stored, LocalDate.of(2026, 11, 24)))
    }

    @Test
    fun theProgressionStepOfTheWeekIsApplied() {
        val pushUps = exercise(
            versionId = "v1",
            id = "push-ups",
            target = ExerciseTarget(sets = 3, repetitions = 10),
            progression = listOf(
                ProgressionStep(1, 2, ExerciseTarget(sets = 3, repetitions = 10)),
                ProgressionStep(3, 4, ExerciseTarget(sets = 3, repetitions = 12)),
                ProgressionStep(5, 8, ExerciseTarget(sets = 4, repetitions = 12))
            )
        )
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(version("v1", effectiveStart = LocalDate.of(2026, 11, 1))),
                days = listOf(
                    day("v1", 1).copy(exercises = listOf(pushUps))
                )
            ),
            today = today
        )

        val weekOne = resolver.resolve(LocalDate.of(2026, 11, 2), null).exercises.first()
        assertEquals(10, (weekOne.prescription as ExercisePrescription.Repetitions).repetitions)

        val weekThree = resolver.resolve(LocalDate.of(2026, 11, 16), null).exercises.first()
        assertEquals(12, (weekThree.prescription as ExercisePrescription.Repetitions).repetitions)
        assertEquals(3, (weekThree.prescription as ExercisePrescription.Repetitions).sets)

        val weekFive = resolver.resolve(LocalDate.of(2026, 11, 30), null).exercises.first()
        assertEquals(4, (weekFive.prescription as ExercisePrescription.Repetitions).sets)
    }

    @Test
    fun aProgressionStepOnlyChangesTheValuesItDefines() {
        val pushUps = exercise(
            versionId = "v1",
            id = "push-ups",
            target = ExerciseTarget(sets = 3, repetitions = 10, durationSeconds = null),
            progression = listOf(ProgressionStep(1, 8, ExerciseTarget(sets = 4)))
        )
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(version("v1", effectiveStart = LocalDate.of(2026, 11, 1))),
                days = listOf(day("v1", 2).copy(exercises = listOf(pushUps)))
            ),
            today = today
        )

        val resolved = resolver.resolve(LocalDate.of(2026, 11, 24), null).exercises.first()
        val prescription = resolved.prescription as ExercisePrescription.Repetitions
        assertEquals(4, prescription.sets)
        assertEquals(10, prescription.repetitions)
    }

    @Test
    fun aSnapshotWinsForAPastDate() {
        val snapshot = WorkoutSnapshot(
            date = LocalDate.of(2026, 11, 23),
            versionId = "v1",
            planId = "plan-1",
            dayType = DayType.EXERCISE,
            dayName = "Old routine",
            programmeWeek = 1,
            exercises = listOf(
                SnapshotExercise(
                    id = "push-ups",
                    name = "Push-ups",
                    description = null,
                    sets = 3,
                    repetitions = 10,
                    durationSeconds = null,
                    restSeconds = null,
                    position = 0
                )
            )
        )
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(version("v2", versionNumber = 2, effectiveStart = LocalDate.of(2026, 11, 24))),
                days = listOf(day("v2", 1, name = "New routine")),
                snapshots = mapOf(LocalDate.of(2026, 11, 23) to snapshot)
            ),
            today = today
        )

        val plan = resolver.resolve(LocalDate.of(2026, 11, 23), null)
        assertEquals("Old routine", plan.focus)
        assertEquals(10, (plan.exercises.first().prescription as ExercisePrescription.Repetitions).repetitions)
    }

    @Test
    fun aSnapshotDoesNotOverrideToday() {
        val snapshot = WorkoutSnapshot(
            date = today,
            versionId = "v1",
            planId = "plan-1",
            dayType = DayType.EXERCISE,
            dayName = "Old routine",
            programmeWeek = 1,
            exercises = emptyList()
        )
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(version("v2", versionNumber = 2, effectiveStart = today)),
                days = listOf(day("v2", 3, name = "New routine")),
                snapshots = mapOf(today to snapshot)
            ),
            today = today
        )

        assertEquals("New routine", resolver.resolve(today, null).focus)
    }

    /**
     * The plan is the only authority of a date that it covers, so a stored day override cannot
     * change what the plan prescribes.
     */
    @Test
    fun aDayTypeOverrideDoesNotChangeThePlan() {
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(version("v1", effectiveStart = firstStart)),
                days = listOf(
                    day("v1", 1).copy(
                        exercises = listOf(exercise("v1", "push-ups"))
                    )
                )
            ),
            today = today
        )

        val plan = resolver.resolve(firstStart, DayType.REST)
        assertEquals(DayType.EXERCISE, plan.dayType)
        assertEquals(1, plan.exercises.size)
    }

    /**
     * A date that no plan version covers still belongs to the legacy programme, so the stored
     * day override decides it there.
     */
    @Test
    fun aDayTypeOverrideDecidesALegacyDate() {
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(version("v1", effectiveStart = firstStart)),
                days = listOf(day("v1", 1))
            ),
            today = today
        )

        val plan = resolver.resolve(LocalDate.of(2026, 11, 2), DayType.REST)
        assertEquals(DayType.REST, plan.dayType)
        assertTrue(plan.exercises.isEmpty())
    }

    @Test
    fun theUpcomingVersionIsFound() {
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(
                    version("v1", effectiveStart = firstStart),
                    version("v2", versionNumber = 2, effectiveStart = secondStart)
                ),
                days = listOf(day("v1", 1), day("v2", 1))
            ),
            today = today
        )

        assertEquals("v1", resolver.activeVersion(today)?.versionId)
        assertEquals("v2", resolver.upcomingVersion(today)?.versionId)
    }

    @Test
    fun theDefinitionOfAStoredVersionCanBeReadBack() {
        val pushUps = exercise("v1", "push-ups", name = "Push-ups")
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(version("v1", name = "My plan")),
                days = listOf(day("v1", 1, name = "Push").copy(exercises = listOf(pushUps)))
            ),
            today = today
        )

        val definition = resolver.definitionFor(resolver.versionFor(firstStart)!!)
        assertEquals("My plan", definition.name)
        assertEquals(1, definition.days.size)
        assertEquals("Push-ups", definition.days.first().exercises.first().name)
    }

    @Test
    fun anExerciseWithoutATargetIsShownAsUnspecified() {
        val resolver = WorkoutPlanResolver(
            catalogue = catalogue(
                versions = listOf(version("v1", effectiveStart = firstStart)),
                days = listOf(
                    day("v1", 1).copy(
                        exercises = listOf(
                            exercise("v1", "mobility", target = ExerciseTarget.EMPTY)
                        )
                    )
                )
            ),
            today = today
        )

        val resolved = resolver.resolve(firstStart, null).exercises.first()
        assertEquals(ExercisePrescription.Unspecified, resolved.prescription)
    }

    @Test
    fun theLegacyResolverStillUsesTheBuiltInProgramme() {
        val resolver = LegacyDayPlanResolver(WeeklySchedule.EMPTY)

        val plan = resolver.resolve(LocalDate.of(2026, 11, 23), null)
        assertNotNull(plan)
        assertEquals(BodyweightWorkoutSchedule.forDay(java.time.DayOfWeek.MONDAY).focus, plan.focus)
        assertNull(plan.versionId)
    }
}
