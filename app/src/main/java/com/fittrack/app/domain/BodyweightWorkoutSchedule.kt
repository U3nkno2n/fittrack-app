package com.fittrack.app.domain

import java.time.DayOfWeek

enum class WorkoutDayKind {
    WORKOUT,
    RECOVERY
}

enum class WorkoutTimeUnit {
    SECONDS,
    MINUTES
}

data class WorkoutDuration(
    val amount: Int,
    val unit: WorkoutTimeUnit
)

sealed interface ExercisePrescription {
    data class Repetitions(
        val sets: Int,
        val repetitions: Int,
        val detail: String? = null
    ) : ExercisePrescription

    data class Duration(
        val sets: Int?,
        val duration: WorkoutDuration,
        val detail: String? = null
    ) : ExercisePrescription

    /** Used when a plan does not prescribe a countable target for an exercise. */
    data object Unspecified : ExercisePrescription
}

data class WorkoutExercise(
    val name: String,
    val prescription: ExercisePrescription,
    val id: String = name,
    val description: String? = null,
    val restSeconds: Int? = null
)

data class WorkoutDay(
    val dayOfWeek: DayOfWeek,
    val kind: WorkoutDayKind,
    val focus: String,
    val exercises: List<WorkoutExercise>
)

object BodyweightWorkoutSchedule {
    private val byDay: Map<DayOfWeek, WorkoutDay> = linkedMapOf(
        DayOfWeek.MONDAY to WorkoutDay(
            dayOfWeek = DayOfWeek.MONDAY,
            kind = WorkoutDayKind.WORKOUT,
            focus = "Push / Core",
            exercises = listOf(
                exercise("Push-ups", repetitions(3, 12)),
                exercise("Pike push-ups", repetitions(3, 8)),
                exercise("Diamond push-ups", repetitions(2, 8)),
                exercise("Plank", duration(3, 40, WorkoutTimeUnit.SECONDS)),
                exercise("Dead bugs", repetitions(3, 12))
            )
        ),
        DayOfWeek.TUESDAY to WorkoutDay(
            dayOfWeek = DayOfWeek.TUESDAY,
            kind = WorkoutDayKind.WORKOUT,
            focus = "Pull / Core",
            exercises = listOf(
                exercise("Prone reverse snow angels", repetitions(3, 12)),
                exercise("Superman pulls", repetitions(3, 12)),
                exercise("Prone Y-T-W raises", repetitions(2, 8, "Each position")),
                exercise("Reverse crunches", repetitions(3, 12)),
                exercise("Side plank", duration(2, 30, WorkoutTimeUnit.SECONDS, "Per side"))
            )
        ),
        DayOfWeek.WEDNESDAY to WorkoutDay(
            dayOfWeek = DayOfWeek.WEDNESDAY,
            kind = WorkoutDayKind.WORKOUT,
            focus = "Legs",
            exercises = listOf(
                exercise("Bodyweight squats", repetitions(3, 15)),
                exercise("Reverse lunges", repetitions(3, 10, "Per leg")),
                exercise("Glute bridges", repetitions(3, 15)),
                exercise("Calf raises", repetitions(3, 20)),
                exercise("Wall sit", duration(3, 40, WorkoutTimeUnit.SECONDS))
            )
        ),
        DayOfWeek.THURSDAY to WorkoutDay(
            dayOfWeek = DayOfWeek.THURSDAY,
            kind = WorkoutDayKind.WORKOUT,
            focus = "Walking / Mobility",
            exercises = listOf(
                exercise("Brisk walk", duration(null, 25, WorkoutTimeUnit.MINUTES)),
                exercise("Hip circles", repetitions(2, 10)),
                exercise("Cat-cow", repetitions(2, 12)),
                exercise("World's greatest stretch", repetitions(2, 5, "Per side")),
                exercise("Shoulder mobility", repetitions(2, 12))
            )
        ),
        DayOfWeek.FRIDAY to WorkoutDay(
            dayOfWeek = DayOfWeek.FRIDAY,
            kind = WorkoutDayKind.WORKOUT,
            focus = "Full Body",
            exercises = listOf(
                exercise("Push-ups", repetitions(3, 10)),
                exercise("Squats", repetitions(3, 15)),
                exercise("Reverse lunges", repetitions(2, 10, "Per leg")),
                exercise("Mountain climbers", duration(3, 30, WorkoutTimeUnit.SECONDS)),
                exercise("Plank", duration(3, 40, WorkoutTimeUnit.SECONDS))
            )
        ),
        DayOfWeek.SATURDAY to WorkoutDay(
            dayOfWeek = DayOfWeek.SATURDAY,
            kind = WorkoutDayKind.WORKOUT,
            focus = "Skill / Core / Static Holds",
            exercises = listOf(
                exercise("Bear hold", duration(3, 30, WorkoutTimeUnit.SECONDS)),
                exercise("Hollow body hold", duration(3, 25, WorkoutTimeUnit.SECONDS)),
                exercise("Crow pose practice", duration(3, 15, WorkoutTimeUnit.SECONDS)),
                exercise("Side plank", duration(2, 30, WorkoutTimeUnit.SECONDS, "Per side")),
                exercise("Wall handstand hold", duration(3, 15, WorkoutTimeUnit.SECONDS))
            )
        ),
        DayOfWeek.SUNDAY to WorkoutDay(
            dayOfWeek = DayOfWeek.SUNDAY,
            kind = WorkoutDayKind.RECOVERY,
            focus = "Full Rest",
            exercises = emptyList()
        )
    )

    val days: List<WorkoutDay> = byDay.values.toList()

    fun forDay(dayOfWeek: DayOfWeek): WorkoutDay = byDay.getValue(dayOfWeek)

    private fun exercise(name: String, prescription: ExercisePrescription) =
        WorkoutExercise(name, prescription)

    private fun repetitions(sets: Int, repetitions: Int, detail: String? = null) =
        ExercisePrescription.Repetitions(sets, repetitions, detail)

    private fun duration(
        sets: Int?,
        amount: Int,
        unit: WorkoutTimeUnit,
        detail: String? = null
    ) = ExercisePrescription.Duration(sets, WorkoutDuration(amount, unit), detail)
}

/**
 * The built-in programme as an editable definition.
 *
 * It is the starting point of the editor when no stored plan exists, so the user can adjust the
 * shipped programme without a file. The exercise identifiers follow the documented format, so the
 * draft is a valid plan document and can be exported and imported again.
 */
fun BodyweightWorkoutSchedule.asDefinition(): WorkoutPlanDefinition {
    val days = DayOfWeek.entries.map { day ->
        val workout = BodyweightWorkoutSchedule.forDay(day)
        val taken = HashSet<String>()
        PlanDayDefinition(
            dayOfWeek = day.value,
            name = workout.focus,
            type = if (workout.kind == WorkoutDayKind.RECOVERY) DayType.REST else DayType.EXERCISE,
            exercises = workout.exercises.mapIndexed { index, exercise ->
                val id = WorkoutPlanRules.suggestedExerciseId(exercise.name, taken)
                taken.add(id)
                PlanExerciseDefinition(
                    id = id,
                    name = exercise.name,
                    description = exercise.prescription.prescriptionDetail(),
                    restSeconds = exercise.restSeconds,
                    target = exercise.prescription.toTarget(),
                    position = index
                )
            }
        )
    }
    return WorkoutPlanDefinition(
        name = "Bodyweight Programme",
        description = "The programme that shipped with FitTrack.",
        durationWeeks = 1,
        days = days
    )
}

/**
 * The weekly schedule of the built-in programme.
 *
 * It describes every weekday exactly as the programme data does, so the built-in programme is
 * the default plan of a new installation and its rest days are the rest days of the programme
 * itself and not a rule that lives outside of it.
 */
fun BodyweightWorkoutSchedule.asSchedule(): WeeklySchedule =
    DayOfWeek.entries.fold(WeeklySchedule.EMPTY) { schedule, day ->
        val workout = BodyweightWorkoutSchedule.forDay(day)
        val type = if (workout.kind == WorkoutDayKind.RECOVERY) DayType.REST else DayType.EXERCISE
        schedule.withType(day.value, type)
    }

/** The detail of a prescription, for example 'Per side'. */
private fun ExercisePrescription.prescriptionDetail(): String? = when (this) {
    is ExercisePrescription.Repetitions -> detail
    is ExercisePrescription.Duration -> detail
    ExercisePrescription.Unspecified -> null
}

/** Converts a prescription into the target of a plan definition. */
fun ExercisePrescription.toTarget(): ExerciseTarget = when (this) {
    is ExercisePrescription.Repetitions -> ExerciseTarget(
        sets = sets,
        repetitions = repetitions,
        durationSeconds = null
    )
    is ExercisePrescription.Duration -> ExerciseTarget(
        sets = sets,
        repetitions = null,
        durationSeconds = if (duration.unit == WorkoutTimeUnit.MINUTES) duration.amount * 60 else duration.amount
    )
    ExercisePrescription.Unspecified -> ExerciseTarget.EMPTY
}
