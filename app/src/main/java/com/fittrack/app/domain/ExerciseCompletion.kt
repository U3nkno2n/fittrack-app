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
    val exercises: List<WorkoutExercise>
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
