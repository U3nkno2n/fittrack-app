package com.fittrack.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The imported workout plan is the only authority of the schedule.
 *
 * A plan decides for every weekday whether it is a workout day or a rest day, and the daily
 * goal, the completion, the streaks and the history all follow that plan. The legacy weekly
 * schedule and a stored day override may never change what the plan prescribes.
 */
class JsonPlanAuthorityTest {
    private val today = LocalDate.of(2026, 11, 25)
    private val monday = LocalDate.of(2026, 11, 23)
    private val sunday = LocalDate.of(2026, 11, 29)

    /**
     * A plan with a workout day on Monday and on Sunday and a rest day on every other weekday.
     */
    private fun definition() = WorkoutPlanDefinition(
        name = "Plan with Sunday training",
        description = null,
        durationWeeks = 4,
        days = listOf(
            PlanDayDefinition(
                dayOfWeek = DayOfWeek.MONDAY.value,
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
            if (day == DayOfWeek.SUNDAY.value) {
                PlanDayDefinition(
                    dayOfWeek = day,
                    name = "Long walk",
                    type = DayType.EXERCISE,
                    exercises = listOf(
                        PlanExerciseDefinition(
                            id = "long-walk",
                            name = "Long walk",
                            target = ExerciseTarget(sets = 1, durationSeconds = 1_500),
                            position = 0
                        )
                    )
                )
            } else {
                PlanDayDefinition(
                    dayOfWeek = day,
                    name = "Rest",
                    type = DayType.REST,
                    exercises = emptyList()
                )
            }
        }
    )

    private fun version(
        versionId: String = "v1",
        planId: String = "plan-1",
        versionNumber: Int = 1,
        effectiveStart: LocalDate = monday,
        effectiveEnd: LocalDate? = null,
        definition: WorkoutPlanDefinition = definition()
    ) = PlanVersion(
        versionId = versionId,
        planId = planId,
        versionNumber = versionNumber,
        name = definition.name,
        description = definition.description,
        durationWeeks = definition.durationWeeks,
        effectiveStart = effectiveStart,
        effectiveEnd = effectiveEnd,
        source = "IMPORT",
        createdAt = 0L
    )

    private fun daysOf(definition: WorkoutPlanDefinition, versionId: String): List<PlanDay> =
        definition.days.map { day ->
            PlanDay(
                dayId = "$versionId-${day.dayOfWeek}",
                versionId = versionId,
                dayOfWeek = day.dayOfWeek,
                name = day.name,
                type = day.type,
                position = day.dayOfWeek,
                exercises = day.exercises.map { exercise ->
                    PlanExercise(
                        exerciseId = exercise.id,
                        dayId = "$versionId-${day.dayOfWeek}",
                        versionId = versionId,
                        name = exercise.name,
                        description = exercise.description,
                        restSeconds = exercise.restSeconds,
                        target = exercise.target,
                        position = exercise.position,
                        progression = exercise.progression
                    )
                }
            )
        }

    private fun resolver(
        versions: List<PlanVersion> = listOf(version()),
        definitions: List<WorkoutPlanDefinition> = listOf(definition()),
        schedule: WeeklySchedule = WeeklySchedule.EMPTY,
        snapshots: Map<LocalDate, WorkoutSnapshot> = emptyMap()
    ): WorkoutPlanResolver {
        val days = definitions.flatMapIndexed { index, definition ->
            daysOf(definition, versions[index].versionId)
        }
        return WorkoutPlanResolver(
            catalogue = WorkoutPlanCatalogue(
                versions = versions,
                days = days,
                snapshots = snapshots
            ),
            legacySchedule = schedule,
            today = today
        )
    }

    @Test
    fun thePlanDecidesEveryWeekdayIncludingSunday() {
        val resolver = resolver()

        assertEquals(DayType.EXERCISE, resolver.resolve(monday, null).dayType)
        assertEquals(DayType.REST, resolver.resolve(LocalDate.of(2026, 11, 24), null).dayType)
        assertEquals(DayType.EXERCISE, resolver.resolve(sunday, null).dayType)
        assertEquals("Long walk", resolver.resolve(sunday, null).focus)
        assertEquals(1, resolver.resolve(sunday, null).exercises.size)
    }

    @Test
    fun theLegacyWeeklyScheduleCannotOverrideThePlan() {
        val schedule = (1..7).fold(WeeklySchedule.EMPTY) { result, day ->
            result.withType(day, DayType.REST)
        }

        val resolver = resolver(schedule = schedule)

        assertEquals(DayType.EXERCISE, resolver.resolve(monday, null).dayType)
        assertEquals(2, resolver.resolve(monday, null).exercises.size)
    }

    @Test
    fun aStoredDayOverrideCannotOverrideThePlan() {
        val resolver = resolver()

        val plan = resolver.resolve(monday, DayType.REST)

        assertEquals(DayType.EXERCISE, plan.dayType)
        assertEquals(2, plan.exercises.size)
    }

    @Test
    fun theDailyGoalAppliesToARestDayOfThePlan() {
        val resolver = resolver()
        val tuesday = LocalDate.of(2026, 11, 24)

        val status = StatusDerivation.statusOf(
            record = DayRecord(tuesday, 8_000, TrackingStatus.OK),
            goal = 8_000,
            today = today,
            historyStart = monday,
            schedule = WeeklySchedule.EMPTY,
            exerciseTrackingStart = monday,
            planResolver = resolver
        )

        assertEquals(DayType.REST, resolver.resolve(tuesday, null).dayType)
        assertEquals(DayStatus.COMPLETED, status)
    }

    @Test
    fun aWorkoutDayOfThePlanNeedsTheGoalAndEveryExercise() {
        val resolver = resolver()
        val withoutExercises = DayRecord(monday, 8_000, TrackingStatus.OK)
        val withEveryExercise = DayRecord(
            date = monday,
            steps = 8_000,
            trackingStatus = TrackingStatus.OK,
            exerciseCompletion = ExerciseCompletion(
                states = mapOf("push-ups" to true, "plank" to true)
            )
        )

        val incomplete = StatusDerivation.statusOf(
            record = withoutExercises,
            goal = 8_000,
            today = today,
            historyStart = monday,
            schedule = WeeklySchedule.EMPTY,
            exerciseTrackingStart = monday,
            planResolver = resolver
        )
        val complete = StatusDerivation.statusOf(
            record = withEveryExercise,
            goal = 8_000,
            today = today,
            historyStart = monday,
            schedule = WeeklySchedule.EMPTY,
            exerciseTrackingStart = monday,
            planResolver = resolver
        )

        assertEquals(DayStatus.MISSED, incomplete)
        assertEquals(DayStatus.COMPLETED, complete)
    }

    @Test
    fun theStreaksFollowThePlanOfTheDate() {
        val resolver = resolver()
        val tuesday = LocalDate.of(2026, 11, 24)
        val records = listOf(
            DayRecord(monday, 8_000, TrackingStatus.OK, exerciseCompletion = completed("push-ups", "plank")),
            // Tuesday is a rest day of the plan, so the goal is enough.
            DayRecord(tuesday, 8_000, TrackingStatus.OK)
        )

        val longest = StreakCalculator.longestStreak(
            records = records,
            goal = 8_000,
            today = today,
            historyStart = monday,
            schedule = WeeklySchedule.EMPTY,
            exerciseTrackingStart = monday,
            planResolver = resolver
        )

        assertEquals(2, longest)
    }

    @Test
    fun theLongestStreakIsNeverLoweredByAPlanChange() {
        val resolver = resolver()
        val records = listOf(
            DayRecord(monday, 8_000, TrackingStatus.OK, exerciseCompletion = completed("push-ups", "plank")),
            DayRecord(LocalDate.of(2026, 11, 24), 8_000, TrackingStatus.OK)
        )

        val computed = StreakCalculator.longestStreak(
            records = records,
            goal = 8_000,
            today = today,
            historyStart = monday,
            schedule = WeeklySchedule.EMPTY,
            exerciseTrackingStart = monday,
            planResolver = resolver
        )

        assertEquals(2, computed)
        assertEquals(7, StreakCalculator.mergeHighWater(7, computed))
    }

    @Test
    fun aDateBeforeTheApprovalKeepsTheBuiltInProgramme() {
        val resolver = resolver()

        val plan = resolver.resolve(monday.minusDays(7), null)

        assertEquals("Push / Core", plan.focus)
        assertEquals(DayType.EXERCISE, plan.dayType)
    }

    @Test
    fun aNewPlanOnlyReplacesTheDatesFromItsEffectiveDate() {
        val secondDefinition = definition().copy(
            name = "Second plan",
            days = definition().days.map { day ->
                if (day.dayOfWeek == DayOfWeek.MONDAY.value) {
                    day.copy(
                        name = "Pull and Core",
                        exercises = listOf(
                            PlanExerciseDefinition(
                                id = "pull-ups",
                                name = "Pull-ups",
                                target = ExerciseTarget(sets = 3, repetitions = 12),
                                position = 0
                            )
                        )
                    )
                } else {
                    day
                }
            }
        )
        val resolver = resolver(
            versions = listOf(
                version("v1", effectiveStart = monday, effectiveEnd = LocalDate.of(2026, 11, 29)),
                version(
                    versionId = "v2",
                    planId = "plan-2",
                    versionNumber = 1,
                    effectiveStart = LocalDate.of(2026, 11, 30)
                )
            ),
            definitions = listOf(definition(), secondDefinition)
        )

        assertEquals("Push and Core", resolver.resolve(monday, null).focus)
        assertEquals("Pull and Core", resolver.resolve(LocalDate.of(2026, 11, 30), null).focus)
    }

    @Test
    fun aSnapshotKeepsThePrescriptionOfAPastDate() {
        val snapshotDate = monday
        val resolver = resolver(
            snapshots = mapOf(
                snapshotDate to WorkoutSnapshot(
                    date = snapshotDate,
                    versionId = "v1",
                    planId = "plan-1",
                    dayType = DayType.EXERCISE,
                    dayName = "Push and Core",
                    programmeWeek = 1,
                    exercises = listOf(
                        SnapshotExercise(
                            id = "push-ups",
                            name = "Push-ups",
                            description = null,
                            sets = 3,
                            repetitions = 12,
                            durationSeconds = null,
                            restSeconds = null,
                            position = 0
                        )
                    )
                )
            )
        )

        val plan = resolver.resolve(snapshotDate, null)

        assertEquals(1, plan.exercises.size)
        assertEquals("push-ups", plan.exercises.single().id)
    }

    @Test
    fun anIncompletePlanIsRefusedWithAClearError() {
        val incomplete = definition().copy(days = definition().days.filterNot { it.dayOfWeek == 3 })

        val errors = WorkoutPlanEditor.validate(incomplete)

        assertTrue(errors.any { it.contains("all seven weekdays") && it.contains("Wednesday") })
    }

    @Test
    fun theBuiltInProgrammeIsACompletePlanWithItsOwnRestDay() {
        val definition = BodyweightWorkoutSchedule.asDefinition()

        assertEquals(7, definition.days.size)
        assertEquals(DayType.REST, definition.dayFor(DayOfWeek.SUNDAY.value)?.type)
        assertTrue(WorkoutPlanEditor.validate(definition).isEmpty())
        assertFalse(
            definition.dayFor(DayOfWeek.SUNDAY.value)?.exercises?.isNotEmpty() == true
        )
    }

    private fun completed(vararg exerciseIds: String) = ExerciseCompletion(
        states = exerciseIds.associateWith { true }
    )
}
