package com.fittrack.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A stored version of a workout plan. Versions are immutable once they are written. */
data class PlanVersion(
    val versionId: String,
    val planId: String,
    val versionNumber: Int,
    val name: String,
    val description: String?,
    val durationWeeks: Int,
    val effectiveStart: LocalDate,
    val effectiveEnd: LocalDate?,
    val source: String,
    val createdAt: Long
)

/** An exercise of a plan day with its progression over the programme weeks. */
data class PlanExercise(
    val exerciseId: String,
    val dayId: String,
    val versionId: String,
    val name: String,
    val description: String?,
    val restSeconds: Int?,
    val target: ExerciseTarget,
    val position: Int,
    val progression: List<ProgressionStep> = emptyList()
)

/** A weekday of a plan version. */
data class PlanDay(
    val dayId: String,
    val versionId: String,
    val dayOfWeek: Int,
    val name: String,
    val type: DayType,
    val position: Int,
    val exercises: List<PlanExercise> = emptyList()
)

/** An exercise as it was prescribed on a past date. */
data class SnapshotExercise(
    val id: String,
    val name: String,
    val description: String?,
    val sets: Int?,
    val repetitions: Int?,
    val durationSeconds: Int?,
    val restSeconds: Int?,
    val position: Int
)

/**
 * The workout that was prescribed on one past date.
 *
 * A snapshot is written once and never rewritten, so a later plan change can never alter what a
 * historical day shows.
 */
data class WorkoutSnapshot(
    val date: LocalDate,
    val versionId: String?,
    val planId: String?,
    val dayType: DayType,
    val dayName: String,
    val programmeWeek: Int?,
    val exercises: List<SnapshotExercise> = emptyList()
)

/** Everything that is needed to resolve any date to its workout. */
data class WorkoutPlanCatalogue(
    val versions: List<PlanVersion> = emptyList(),
    val days: List<PlanDay> = emptyList(),
    val snapshots: Map<LocalDate, WorkoutSnapshot> = emptyMap()
) {
    fun version(versionId: String): PlanVersion? = versions.firstOrNull { it.versionId == versionId }
}

/** Resolves the workout of a date. */
fun interface DayPlanResolver {
    fun resolve(date: LocalDate, dayTypeOverride: DayType?): WorkoutPlan
}

/**
 * The resolver of the built-in programme that shipped with FitTrack v1.
 *
 * It stays the fallback for every date that no stored plan version covers, so the v1 behaviour
 * and the v1 history keep working unchanged. The built-in programme treats Sunday as a full rest
 * day, and the weekly schedule of the legacy programme does the same.
 */
class LegacyDayPlanResolver(
    private val schedule: WeeklySchedule = WeeklySchedule.EMPTY
) : DayPlanResolver {
    override fun resolve(date: LocalDate, dayTypeOverride: DayType?): WorkoutPlan =
        WorkoutPlanner.forDate(date, dayTypeOverride ?: schedule.effectiveType(date))
}

/**
 * Resolves a date to the plan version that was effective on it.
 *
 * A stored snapshot always wins for a past date, because it records exactly what the user saw
 * and checked off on that day. Every other date is resolved through the effective dates of the
 * immutable plan versions.
 *
 * A plan version is the only authority for the dates that it covers. The legacy weekly schedule
 * and a stored day override only decide the dates that no version covers, so they can never
 * change what an imported plan prescribes.
 *
 * The resolver never forces a weekday to a rest day. A stored plan decides on its own which of
 * its days carry exercises, so a custom plan may prescribe Sunday exercises and may prescribe a
 * Sunday rest day. Only the built-in programme keeps its Sunday full rest day, and it is used
 * for every date that no stored plan version covers.
 */
class WorkoutPlanResolver(
    private val catalogue: WorkoutPlanCatalogue,
    private val legacySchedule: WeeklySchedule = WeeklySchedule.EMPTY,
    private val today: LocalDate = LocalDate.now()
) : DayPlanResolver {

    override fun resolve(date: LocalDate, dayTypeOverride: DayType?): WorkoutPlan {
        val snapshot = catalogue.snapshots[date]
        if (date.isBefore(today) && snapshot != null) {
            return snapshot.toWorkoutPlan()
        }
        val version = versionFor(date) ?: return legacyPlan(date, dayTypeOverride)
        val week = programmeWeek(version, date)
        val day = catalogue.days.firstOrNull {
            it.versionId == version.versionId && it.dayOfWeek == date.dayOfWeek.value
        } ?: return restPlan(version.versionId, week)
        // The plan decides what the date prescribes. The legacy weekly schedule and a stored day
        // override are never allowed to change an imported plan.
        val dayType = day.type
        val exercises = if (dayType == DayType.REST) {
            emptyList()
        } else {
            day.exercises.sortedBy { it.position }.map { it.toWorkoutExercise(week) }
        }
        return WorkoutPlan(
            dayType = dayType,
            focus = day.name,
            exercises = exercises,
            versionId = version.versionId,
            programmeWeek = week
        )
    }

    /**
     * The weekdays that a version does not define.
     *
     * Every plan that is imported or saved from now on defines all seven weekdays. A version
     * that was stored before that rule can miss a weekday, and the app reports it instead of
     * hiding it.
     */
    fun missingWeekdays(version: PlanVersion): List<Int> = DayOfWeek.entries
        .map { it.value }
        .filter { dayOfWeek ->
            catalogue.days.none { it.versionId == version.versionId && it.dayOfWeek == dayOfWeek }
        }

    /** The version that was effective on [date], or null when no stored plan covered it. */
    fun versionFor(date: LocalDate): PlanVersion? =
        catalogue.versions
            .filter { version ->
                !date.isBefore(version.effectiveStart) &&
                    (version.effectiveEnd == null || !date.isAfter(version.effectiveEnd))
            }
            .maxWithOrNull(compareBy({ it.effectiveStart }, { it.versionNumber }))

    /** The version that is effective today. */
    fun activeVersion(date: LocalDate): PlanVersion? = versionFor(date)

    /** The next version that starts after [date], when one is already scheduled. */
    fun upcomingVersion(date: LocalDate): PlanVersion? =
        catalogue.versions
            .filter { it.effectiveStart.isAfter(date) }
            .minWithOrNull(compareBy({ it.effectiveStart }, { it.versionNumber }))

    /**
     * The programme week of [date] inside [version].
     *
     * The programme starts with the first version of the plan, so a plan that is edited halfway
     * keeps counting the weeks of the original programme. The week never leaves the configured
     * programme duration.
     */
    fun programmeWeek(version: PlanVersion, date: LocalDate): Int {
        val programmeStart = catalogue.versions
            .filter { it.planId == version.planId }
            .minOfOrNull { it.effectiveStart }
            ?: version.effectiveStart
        if (date.isBefore(programmeStart)) return 1
        val weeks = ChronoUnit.WEEKS.between(programmeStart, date).toInt()
        return (weeks + 1).coerceIn(1, version.durationWeeks.coerceAtLeast(1))
    }

    /** The editable definition of a stored version. */
    fun definitionFor(version: PlanVersion): WorkoutPlanDefinition {
        val days = catalogue.days
            .filter { it.versionId == version.versionId }
            .sortedBy { it.dayOfWeek }
            .map { day ->
                PlanDayDefinition(
                    dayOfWeek = day.dayOfWeek,
                    name = day.name,
                    type = day.type,
                    exercises = day.exercises
                        .sortedBy { it.position }
                        .map { exercise ->
                            PlanExerciseDefinition(
                                id = exercise.exerciseId,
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
        return WorkoutPlanDefinition(
            name = version.name,
            description = version.description,
            durationWeeks = version.durationWeeks,
            days = days
        )
    }

    private fun legacyPlan(date: LocalDate, dayTypeOverride: DayType?): WorkoutPlan =
        LegacyDayPlanResolver(legacySchedule).resolve(date, dayTypeOverride)

    /**
     * The plan of a weekday that a stored version does not define.
     *
     * Every plan that is imported or saved defines all seven weekdays, so this only happens for
     * a version that was stored before that rule. Such a version keeps the rest day that it
     * always had, and the app reports the missing weekday instead of hiding it.
     */
    private fun restPlan(versionId: String, week: Int): WorkoutPlan = WorkoutPlan(
        dayType = DayType.REST,
        focus = "Rest",
        exercises = emptyList(),
        versionId = versionId,
        programmeWeek = week
    )
}

/** Resolves the target of an exercise for a programme week. */
fun PlanExercise.resolvedTarget(week: Int): ExerciseTarget {
    val step = progression.firstOrNull { week >= it.fromWeek && week <= it.toWeek } ?: return target
    val sets = step.target.sets ?: target.sets
    return when {
        step.target.repetitions != null -> ExerciseTarget.of(
            sets = sets,
            repetitions = step.target.repetitions
        )

        step.target.durationSeconds != null -> ExerciseTarget.of(
            sets = sets,
            durationSeconds = step.target.durationSeconds
        )

        else -> ExerciseTarget.of(
            sets = sets,
            repetitions = target.repetitions,
            durationSeconds = target.durationSeconds
        )
    }
}

fun PlanExercise.toWorkoutExercise(week: Int): WorkoutExercise {
    val resolved = resolvedTarget(week)
    return WorkoutExercise(
        name = name,
        prescription = resolved.toPrescription(),
        id = exerciseId,
        description = description,
        restSeconds = restSeconds
    )
}

fun ExerciseTarget.toPrescription(): ExercisePrescription = when {
    repetitions != null -> ExercisePrescription.Repetitions(
        sets = sets ?: 1,
        repetitions = repetitions
    )
    durationSeconds != null -> ExercisePrescription.Duration(
        sets = sets,
        duration = WorkoutDuration(durationSeconds, WorkoutTimeUnit.SECONDS)
    )
    else -> ExercisePrescription.Unspecified
}

fun WorkoutSnapshot.toWorkoutPlan(): WorkoutPlan = WorkoutPlan(
    dayType = dayType,
    focus = dayName,
    exercises = exercises.sortedBy { it.position }.map { exercise ->
        WorkoutExercise(
            name = exercise.name,
            prescription = ExerciseTarget(
                sets = exercise.sets,
                repetitions = exercise.repetitions,
                durationSeconds = exercise.durationSeconds
            ).toPrescription(),
            id = exercise.id,
            description = exercise.description,
            restSeconds = exercise.restSeconds
        )
    },
    versionId = versionId,
    programmeWeek = programmeWeek
)
