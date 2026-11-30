package com.fittrack.app.ui

import com.fittrack.app.domain.DayRecord
import com.fittrack.app.domain.DayStatus
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseActivitySummary
import com.fittrack.app.domain.ExerciseCompletion
import com.fittrack.app.domain.FitTrackDayState
import com.fittrack.app.domain.PendingSubmission
import com.fittrack.app.domain.PlanDayDefinition
import com.fittrack.app.domain.PlanExerciseDefinition
import com.fittrack.app.domain.PlanVersion
import com.fittrack.app.domain.StatusDerivation
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.domain.WorkoutPlan
import com.fittrack.app.domain.WorkoutPlanDefinition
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
    /** The workout that the plan prescribed for this date, for example 'Push / Core'. */
    val focus: String = "",
    val trackingStatus: TrackingStatus?,
    val hasOverride: Boolean,
    val isToday: Boolean,
    val hasActivityRecord: Boolean = true
)

/** The screens that can be opened on top of the three tabs. */
sealed interface FitTrackRoute {
    data object Root : FitTrackRoute

    data object ActivePlan : FitTrackRoute

    data object PlanEditor : FitTrackRoute

    data object PendingSubmissions : FitTrackRoute

    data class SubmissionReview(val submissionId: String) : FitTrackRoute
}

/** The plan that is effective today. */
data class ActivePlanUi(
    val versionId: String,
    val planId: String,
    val name: String,
    val description: String?,
    val versionNumber: Int,
    val effectiveStart: LocalDate,
    val effectiveEnd: LocalDate?,
    val durationWeeks: Int,
    val programmeWeek: Int?,
    val workoutDayCount: Int,
    val restDayCount: Int,
    val exerciseCount: Int,
    /** The weekdays that this version does not define. Only a version of an older build has them. */
    val missingWeekdays: List<String> = emptyList()
)

/** The workout plan section of the settings screen. */
data class PlanOverview(
    val active: ActivePlanUi? = null,
    val activeDefinition: WorkoutPlanDefinition? = null,
    val upcoming: ActivePlanUi? = null,
    val pending: List<PendingSubmission> = emptyList(),
    val hasStoredPlan: Boolean = false
)

/** The draft of the in-app editor. */
data class WorkoutPlanEditorState(
    val definition: WorkoutPlanDefinition,
    val basePlanId: String?,
    /** The definition the draft was built from, so a renamed exercise keeps its check-offs. */
    val baseDefinition: WorkoutPlanDefinition? = null,
    val effectiveStart: LocalDate,
    val errors: List<String> = emptyList(),
    val saving: Boolean = false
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
    val historicalDay: FitTrackDayState? = null,
    val plan: PlanOverview = PlanOverview(),
    val activity: ExerciseActivitySummary? = null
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
        exerciseTrackingStart: LocalDate? = null,
        planResolver: com.fittrack.app.domain.DayPlanResolver =
            com.fittrack.app.domain.LegacyDayPlanResolver(schedule)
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
            val plan = planResolver.resolve(date, record?.dayTypeOverride)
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
                        exerciseTrackingStart = exerciseTrackingStart,
                        planResolver = planResolver
                    )
                },
                dayType = plan.dayType,
                focus = plan.focus,
                trackingStatus = record?.trackingStatus,
                hasOverride = record?.dayTypeOverride != null,
                isToday = date == today,
                hasActivityRecord = record?.hasActivityRecord ?: false
            )
        }
    }
}

/** The days of a plan definition, ordered from Monday to Sunday. */
internal fun WorkoutPlanDefinition.orderedDays(): List<PlanDayDefinition> =
    days.sortedBy { it.dayOfWeek }

/** The exercises of a plan day in their planned order. */
internal fun PlanDayDefinition.orderedExercises(): List<PlanExerciseDefinition> =
    exercises.sortedBy { it.position }
