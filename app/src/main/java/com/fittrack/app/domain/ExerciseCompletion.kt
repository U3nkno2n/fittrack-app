package com.fittrack.app.domain

import java.time.LocalDate

data class ExerciseCompletion(
    val states: Map<String, Boolean> = emptyMap()
) {
    fun completedCount(exercises: List<WorkoutExercise>): Int =
        exercises.count { states[it.id] == true }

    fun isComplete(exercises: List<WorkoutExercise>): Boolean =
        exercises.isNotEmpty() && exercises.all { states[it.id] == true }

    val isEmpty: Boolean
        get() = states.isEmpty()

    companion object {
        val EMPTY = ExerciseCompletion()
    }
}

data class WorkoutPlan(
    val dayType: DayType,
    val focus: String,
    val exercises: List<WorkoutExercise>,
    val versionId: String? = null,
    val programmeWeek: Int? = null
) {
    val requiresExercises: Boolean
        get() = dayType == DayType.EXERCISE && exercises.isNotEmpty()
}

object WorkoutPlanner {
    fun forDate(date: LocalDate, scheduledType: DayType): WorkoutPlan {
        val canonical = BodyweightWorkoutSchedule.forDay(date.dayOfWeek)
        val dayType = if (canonical.kind == WorkoutDayKind.RECOVERY) {
            DayType.REST
        } else {
            scheduledType
        }
        return WorkoutPlan(
            dayType = dayType,
            focus = canonical.focus,
            exercises = if (dayType == DayType.REST) emptyList() else canonical.exercises
        )
    }
}

/**
 * Untracked dates before [exerciseTrackingStart] retain legacy step-only completion. Recording any
 * exercise on such a date opts that date into the explicit workout rules.
 */
data class DayCompletionPolicy(
    val goal: Int,
    val schedule: WeeklySchedule,
    val exerciseTrackingStart: LocalDate? = null,
    val planResolver: DayPlanResolver = LegacyDayPlanResolver(schedule)
) {
    fun planFor(record: DayRecord): WorkoutPlan = planResolver.resolve(
        date = record.date,
        dayTypeOverride = record.dayTypeOverride
    )

    fun isWorkoutComplete(record: DayRecord): Boolean {
        val plan = planFor(record)
        if (!plan.requiresExercises) return true
        val isUntrackedLegacyDay = record.exerciseCompletion.isEmpty &&
            (exerciseTrackingStart == null || record.date.isBefore(exerciseTrackingStart))
        if (isUntrackedLegacyDay) return true
        return record.exerciseCompletion.isComplete(plan.exercises)
    }

    fun isDayComplete(record: DayRecord): Boolean =
        goal > 0 && record.steps >= goal && isWorkoutComplete(record)
}
