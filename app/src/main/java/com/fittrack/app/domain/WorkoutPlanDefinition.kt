package com.fittrack.app.domain

/**
 * The prescription of one exercise for one programme week.
 *
 * A target never mixes repetition and duration counts: an exercise is either counted in
 * repetitions or held for a duration. Missing values mean "not prescribed", they are never
 * replaced by invented numbers.
 */
data class ExerciseTarget(
    val sets: Int? = null,
    val repetitions: Int? = null,
    val durationSeconds: Int? = null
) {
    val hasRepetitions: Boolean get() = repetitions != null
    val hasDuration: Boolean get() = durationSeconds != null

    /** True when the target counts repetitions and holds a duration at the same time. */
    val mixesTargets: Boolean get() = hasRepetitions && hasDuration

    fun isEmpty(): Boolean = sets == null && repetitions == null && durationSeconds == null

    companion object {
        val EMPTY = ExerciseTarget()

        /**
         * Builds a target that never mixes repetitions and a duration.
         *
         * Repetitions win when both are given, so a target can never carry two kinds of count.
         */
        fun of(
            sets: Int? = null,
            repetitions: Int? = null,
            durationSeconds: Int? = null
        ): ExerciseTarget = if (repetitions != null) {
            ExerciseTarget(sets = sets, repetitions = repetitions)
        } else {
            ExerciseTarget(sets = sets, durationSeconds = durationSeconds)
        }
    }
}

/** One progression step of an exercise: the target that applies from [fromWeek] to [toWeek]. */
data class ProgressionStep(
    val fromWeek: Int,
    val toWeek: Int,
    val target: ExerciseTarget
)

/** An exercise of a plan day, including the optional progression over the programme weeks. */
data class PlanExerciseDefinition(
    val id: String,
    val name: String,
    val description: String? = null,
    val restSeconds: Int? = null,
    val target: ExerciseTarget = ExerciseTarget.EMPTY,
    val position: Int = 0,
    val progression: List<ProgressionStep> = emptyList()
)

/** One weekday of a plan. Rest days never carry exercises. */
data class PlanDayDefinition(
    val dayOfWeek: Int,
    val name: String = "",
    val type: DayType = DayType.EXERCISE,
    val exercises: List<PlanExerciseDefinition> = emptyList()
)

/**
 * A complete workout plan definition. This is the value that is parsed from JSON, stored with a
 * plan version and edited in the in-app editor.
 */
data class WorkoutPlanDefinition(
    val name: String,
    val description: String? = null,
    val durationWeeks: Int,
    val days: List<PlanDayDefinition>
) {
    val workoutDays: List<PlanDayDefinition> get() = days.filter { it.type == DayType.EXERCISE }
    val restDays: List<PlanDayDefinition> get() = days.filter { it.type == DayType.REST }
    val exerciseCount: Int get() = days.sumOf { it.exercises.size }

    fun dayFor(dayOfWeek: Int): PlanDayDefinition? =
        days.firstOrNull { it.dayOfWeek == dayOfWeek }
}
