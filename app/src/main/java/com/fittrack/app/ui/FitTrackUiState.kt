package com.fittrack.app.ui

import com.fittrack.app.domain.DayRecord
import com.fittrack.app.domain.DayStatus
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseCompletion
import com.fittrack.app.domain.FitTrackDayState
import com.fittrack.app.domain.StatusDerivation
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.domain.WorkoutPlan
import com.fittrack.app.domain.WorkoutPlanner
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class WeekDayUi(
    val date: LocalDate,
    val dayOfWeek: DayOfWeek,
    val steps: Int,
    val status: DayStatus,
    val dayType: DayType,
    val trackingStatus: TrackingStatus?,
    val hasOverride: Boolean,
    val isToday: Boolean,
    val hasActivityRecord: Boolean = true
)

data class FitTrackUiState(
    val setupComplete: Boolean = false,
    val goal: Int? = null,
    val schedule: WeeklySchedule = WeeklySchedule.EMPTY,
    val steps: Int = 0,
    val status: DayStatus = DayStatus.PENDING,
    val dayType: DayType = DayType.EXERCISE,
    val estimatedKcal: Double = 0.0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val trackingStatus: TrackingStatus = TrackingStatus.OK,
    val trackingStartedAt: Long? = null,
    val historyStartEpochDay: Long? = null,
    val week: List<WeekDayUi> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val selectedDate: LocalDate = today,
    val workoutPlan: WorkoutPlan? = null,
    val exerciseCompletion: ExerciseCompletion = ExerciseCompletion.EMPTY,
    val canEditWorkout: Boolean = true,
    val todayDay: FitTrackDayState? = null,
    val historicalDay: FitTrackDayState? = null
)

internal fun FitTrackUiState.todayDayState(): FitTrackDayState = todayDay ?: FitTrackDayState(
    date = today,
    steps = steps,
    status = status,
    dayType = dayType,
    estimatedKcal = estimatedKcal,
    currentStreak = currentStreak,
    longestStreak = longestStreak,
    trackingStatus = trackingStatus,
    workoutPlan = workoutPlan ?: WorkoutPlanner.forDate(today, dayType),
    exerciseCompletion = exerciseCompletion,
    hasActivityRecord = true,
    canEditWorkout = canEditWorkout
)

object WeekPlan {
    fun daysOfWeek(today: LocalDate): List<LocalDate> {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return (0..6).map { monday.plusDays(it.toLong()) }
    }

    fun build(
        today: LocalDate,
        goal: Int,
        schedule: WeeklySchedule,
        historyStart: LocalDate?,
        records: List<DayRecord>,
        exerciseTrackingStart: LocalDate? = null
    ): List<WeekDayUi> {
        val byDate = records.associateBy { it.date }
        return daysOfWeek(today).map { date ->
            val record = byDate[date]
            val effective = DayRecord(
                date = date,
                steps = record?.steps ?: 0,
                trackingStatus = record?.trackingStatus ?: TrackingStatus.OK,
                dayTypeOverride = record?.dayTypeOverride,
                exerciseCompletion = record?.exerciseCompletion ?: ExerciseCompletion.EMPTY,
                hasActivityRecord = record?.hasActivityRecord ?: false
            )
            WeekDayUi(
                date = date,
                dayOfWeek = date.dayOfWeek,
                steps = effective.steps,
                status = if (goal <= 0) {
                    DayStatus.PENDING
                } else {
                    StatusDerivation.statusOf(
                        record = effective,
                        goal = goal,
                        today = today,
                        historyStart = historyStart,
                        schedule = schedule,
                        exerciseTrackingStart = exerciseTrackingStart
                    )
                },
                dayType = WorkoutPlanner.forDate(
                    date,
                    schedule.effectiveType(date, record?.dayTypeOverride)
                ).dayType,
                trackingStatus = record?.trackingStatus,
                hasOverride = record?.dayTypeOverride != null,
                isToday = date == today,
                hasActivityRecord = record?.hasActivityRecord ?: false
            )
        }
    }
}
