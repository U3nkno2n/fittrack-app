package com.fittrack.app.ui

import com.fittrack.app.data.AppSettings
import com.fittrack.app.data.DailyActivityEntity
import com.fittrack.app.data.ExerciseCompletionEntity
import com.fittrack.app.data.toDayRecord
import com.fittrack.app.data.toExerciseCompletion
import com.fittrack.app.domain.DayRecord
import com.fittrack.app.domain.ExerciseActivityCalculator
import com.fittrack.app.domain.ExerciseCompletion
import com.fittrack.app.domain.FitTrackDayState
import com.fittrack.app.domain.FitTrackStateBuilder
import com.fittrack.app.domain.PendingSubmission
import com.fittrack.app.domain.PlanVersion
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.domain.WorkoutPlanCatalogue
import com.fittrack.app.domain.WorkoutPlanResolver
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Builds the state that every screen renders.
 *
 * The composer is a pure function of the stored data, so the rules of the dashboard, the week
 * and the plan section are tested without a database.
 */
internal object FitTrackStateComposer {

    fun compose(
        settings: AppSettings,
        schedule: WeeklySchedule,
        rows: List<DailyActivityEntity>,
        completionRows: List<ExerciseCompletionEntity>,
        catalogue: WorkoutPlanCatalogue,
        submissions: List<PendingSubmission>,
        exerciseTrackingStart: LocalDate,
        requestedDate: LocalDate?,
        today: LocalDate
    ): FitTrackUiState {
        val goal = settings.goalSteps ?: 0
        val historyStart = settings.historyStartEpochDay?.let { LocalDate.ofEpochDay(it) }
        val records = buildRecords(rows, completionRows)
        val resolver = resolverFor(catalogue, schedule, today)
        val todayState = buildDayState(
            schedule = schedule,
            records = records,
            date = today,
            today = today,
            goal = goal,
            historyStart = historyStart,
            storedLongestStreak = settings.longestStreak,
            exerciseTrackingStart = exerciseTrackingStart,
            resolver = resolver
        )
        val historicalState = requestedDate?.let { date ->
            buildDayState(
                schedule = schedule,
                records = records,
                date = date,
                today = today,
                goal = goal,
                historyStart = historyStart,
                storedLongestStreak = settings.longestStreak,
                exerciseTrackingStart = exerciseTrackingStart,
                resolver = resolver
            )
        }
        val selectedState = historicalState ?: todayState
        val activity = ExerciseActivityCalculator.calculate(
            today = today,
            resolver = resolver,
            completionByDate = records.associate { it.date to it.exerciseCompletion },
            recordsByDate = records.associateBy { it.date },
            historyStart = historyStart,
            exerciseTrackingStart = exerciseTrackingStart
        )
        return FitTrackUiState(
            setupComplete = settings.setupComplete && settings.goalSteps != null,
            goal = settings.goalSteps,
            schedule = schedule,
            steps = selectedState.steps,
            status = selectedState.status,
            dayType = selectedState.dayType,
            estimatedKcal = selectedState.estimatedKcal,
            currentStreak = selectedState.currentStreak,
            longestStreak = selectedState.longestStreak,
            trackingStatus = selectedState.trackingStatus,
            trackingStartedAt = settings.trackingStartedAt,
            historyStartEpochDay = settings.historyStartEpochDay,
            week = WeekPlan.build(
                today = today,
                goal = goal,
                schedule = schedule,
                historyStart = historyStart,
                records = records,
                exerciseTrackingStart = exerciseTrackingStart,
                planResolver = resolver
            ),
            today = today,
            selectedDate = selectedState.date,
            workoutPlan = selectedState.workoutPlan,
            exerciseCompletion = selectedState.exerciseCompletion,
            canEditWorkout = selectedState.canEditWorkout,
            todayDay = todayState,
            historicalDay = historicalState,
            plan = PlanOverview(
                active = resolver.activeVersion(today)?.let { activePlanUi(it, resolver, today) },
                activeDefinition = resolver.activeVersion(today)?.let { resolver.definitionFor(it) },
                upcoming = resolver.upcomingVersion(today)?.let { activePlanUi(it, resolver, today) },
                pending = submissions,
                hasStoredPlan = catalogue.versions.isNotEmpty()
            ),
            activity = activity
        )
    }

    fun resolverFor(
        catalogue: WorkoutPlanCatalogue,
        schedule: WeeklySchedule,
        today: LocalDate
    ): WorkoutPlanResolver = WorkoutPlanResolver(catalogue, schedule, today)

    private fun activePlanUi(
        version: PlanVersion,
        resolver: WorkoutPlanResolver,
        today: LocalDate
    ): ActivePlanUi {
        val definition = resolver.definitionFor(version)
        return ActivePlanUi(
            versionId = version.versionId,
            planId = version.planId,
            name = version.name,
            description = version.description,
            versionNumber = version.versionNumber,
            effectiveStart = version.effectiveStart,
            effectiveEnd = version.effectiveEnd,
            durationWeeks = version.durationWeeks,
            programmeWeek = resolver.programmeWeek(version, today),
            workoutDayCount = definition.workoutDays.size,
            restDayCount = definition.restDays.size,
            exerciseCount = definition.exerciseCount,
            missingWeekdays = resolver.missingWeekdays(version).map { dayOfWeek ->
                DayOfWeek.of(dayOfWeek).name.lowercase().replaceFirstChar { it.uppercase() }
            }
        )
    }

    private fun buildDayState(
        schedule: WeeklySchedule,
        records: List<DayRecord>,
        date: LocalDate,
        today: LocalDate,
        goal: Int,
        historyStart: LocalDate?,
        storedLongestStreak: Int,
        exerciseTrackingStart: LocalDate,
        resolver: WorkoutPlanResolver
    ): FitTrackDayState = FitTrackStateBuilder.build(
        records = records,
        schedule = schedule,
        goal = goal,
        today = today,
        historyStart = historyStart,
        storedLongestStreak = storedLongestStreak,
        selectedDate = date,
        exerciseTrackingStart = exerciseTrackingStart,
        planResolver = resolver
    )

    internal fun buildRecords(
        rows: List<DailyActivityEntity>,
        completionRows: List<ExerciseCompletionEntity>
    ): List<DayRecord> {
        val completionByDay = completionRows
            .groupBy { it.dateEpochDay }
            .mapValues { (_, entries) -> entries.toExerciseCompletion() }
        val rowsByDay = rows.associateBy { it.dateEpochDay }
        val dates = (rowsByDay.keys + completionByDay.keys).sorted()
        return dates.map { epochDay ->
            val row = rowsByDay[epochDay]
            val completion = completionByDay[epochDay] ?: ExerciseCompletion.EMPTY
            if (row != null) {
                row.toDayRecord(completion)
            } else {
                DayRecord(
                    date = LocalDate.ofEpochDay(epochDay),
                    steps = 0,
                    trackingStatus = TrackingStatus.OK,
                    exerciseCompletion = completion,
                    hasActivityRecord = false
                )
            }
        }
    }
}
