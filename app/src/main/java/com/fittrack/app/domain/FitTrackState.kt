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
    val exerciseCompletion: ExerciseCompletion
)

object FitTrackStateBuilder {
    fun build(
        records: List<DayRecord>,
        schedule: WeeklySchedule,
        goal: Int,
        today: LocalDate,
        historyStart: LocalDate?,
        storedLongestStreak: Int,
        selectedDate: LocalDate = today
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
                historyStart = historyStart
            )
        }
        val workoutPlan = WorkoutPlanner.forDate(
            date = selectedDate,
            scheduledType = schedule.effectiveType(selectedDate, selectedRecord?.dayTypeOverride)
        )
        val currentStreak = StreakCalculator.currentStreak(records, goal, today, historyStart)
        val computedLongest = StreakCalculator.longestStreak(records, goal, historyStart)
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
            exerciseCompletion = selectedRecord?.exerciseCompletion ?: ExerciseCompletion.EMPTY
        )
    }
}
