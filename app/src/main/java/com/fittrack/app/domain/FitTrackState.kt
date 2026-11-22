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
    val trackingStatus: TrackingStatus
)

object FitTrackStateBuilder {
    fun build(
        records: List<DayRecord>,
        schedule: WeeklySchedule,
        goal: Int,
        today: LocalDate,
        historyStart: LocalDate?,
        storedLongestStreak: Int
    ): FitTrackDayState {
        val todayRecord = records.firstOrNull { it.date == today }
        val steps = todayRecord?.steps ?: 0
        val status = if (goal <= 0) {
            DayStatus.PENDING
        } else {
            StatusDerivation.statusOf(
                record = todayRecord ?: DayRecord(today, 0, TrackingStatus.OK),
                goal = goal,
                today = today,
                historyStart = historyStart
            )
        }
        val currentStreak = StreakCalculator.currentStreak(records, goal, today, historyStart)
        val computedLongest = StreakCalculator.longestStreak(records, goal, historyStart)
        return FitTrackDayState(
            date = today,
            steps = steps,
            status = status,
            dayType = schedule.effectiveType(today, todayRecord?.dayTypeOverride),
            estimatedKcal = CalorieEstimator.estimateKcal(steps),
            currentStreak = currentStreak,
            longestStreak = StreakCalculator.mergeHighWater(storedLongestStreak, computedLongest),
            trackingStatus = todayRecord?.trackingStatus ?: TrackingStatus.OK
        )
    }
}
