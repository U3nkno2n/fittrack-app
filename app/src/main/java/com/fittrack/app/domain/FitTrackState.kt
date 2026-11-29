package com.fittrack.app.domain

import java.time.LocalDate

data class FitTrackDayState(
    val date: LocalDate,
    val steps: Int,
    val status: DayStatus,
    val dayType: DayType,
    val estimatedKcal: Double,
    val currentStreak: Int,
    val longestStreak: Int,
    val trackingStatus: TrackingStatus,
    val workoutPlan: WorkoutPlan,
    val exerciseCompletion: ExerciseCompletion,
    val hasActivityRecord: Boolean,
    val canEditWorkout: Boolean
)

object FitTrackStateBuilder {
    fun build(
        records: List<DayRecord>,
        schedule: WeeklySchedule,
        goal: Int,
        today: LocalDate,
        historyStart: LocalDate?,
        storedLongestStreak: Int,
        selectedDate: LocalDate = today,
        exerciseTrackingStart: LocalDate? = null,
        planResolver: DayPlanResolver = LegacyDayPlanResolver(schedule)
    ): FitTrackDayState {
        val selectedRecord = records.firstOrNull { it.date == selectedDate }
        val steps = selectedRecord?.steps ?: 0
        val status = if (goal <= 0) {
            DayStatus.PENDING
        } else {
            StatusDerivation.statusOf(
                record = selectedRecord ?: DayRecord(selectedDate, 0, TrackingStatus.OK),
                goal = goal,
                today = today,
                historyStart = historyStart,
                schedule = schedule,
                exerciseTrackingStart = exerciseTrackingStart,
                planResolver = planResolver
            )
        }
        val workoutPlan = planResolver.resolve(
            date = selectedDate,
            dayTypeOverride = selectedRecord?.dayTypeOverride
        )
        val currentStreak = StreakCalculator.currentStreak(
            records = records,
            goal = goal,
            today = today,
            historyStart = historyStart,
            schedule = schedule,
            exerciseTrackingStart = exerciseTrackingStart,
            planResolver = planResolver
        )
        val computedLongest = StreakCalculator.longestStreak(
            records = records,
            goal = goal,
            today = today,
            historyStart = historyStart,
            schedule = schedule,
            exerciseTrackingStart = exerciseTrackingStart,
            planResolver = planResolver
        )
        val canEditWorkout = workoutPlan.requiresExercises &&
            historyStart != null &&
            !selectedDate.isBefore(historyStart) &&
            !selectedDate.isAfter(today)
        return FitTrackDayState(
            date = selectedDate,
            steps = steps,
            status = status,
            dayType = workoutPlan.dayType,
            estimatedKcal = CalorieEstimator.estimateKcal(steps),
            currentStreak = currentStreak,
            longestStreak = StreakCalculator.mergeHighWater(storedLongestStreak, computedLongest),
            trackingStatus = selectedRecord?.trackingStatus ?: TrackingStatus.OK,
            workoutPlan = workoutPlan,
            exerciseCompletion = selectedRecord?.exerciseCompletion ?: ExerciseCompletion.EMPTY,
            hasActivityRecord = selectedRecord?.hasActivityRecord ?: false,
            canEditWorkout = canEditWorkout
        )
    }
}
