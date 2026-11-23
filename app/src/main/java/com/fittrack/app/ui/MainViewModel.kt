package com.fittrack.app.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fittrack.app.data.AppDatabase
import com.fittrack.app.data.AppSettings
import com.fittrack.app.data.DailyActivityEntity
import com.fittrack.app.data.SettingsStore
import com.fittrack.app.data.StepRepository
import com.fittrack.app.data.toDayRecord
import com.fittrack.app.domain.DayStatus
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.FitTrackStateBuilder
import com.fittrack.app.domain.GoalChoices
import com.fittrack.app.domain.StreakCalculator
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.tracking.markTrackingUnavailable
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: StepRepository = StepRepository(AppDatabase.get(application), SettingsStore(application))
) : AndroidViewModel(application) {

    private val source = combine(
        repository.settingsFlow,
        repository.scheduleFlow,
        repository.dailyRowsFlow
    ) { settings, schedule, rows -> Triple(settings, schedule, rows) }

    val uiState: StateFlow<FitTrackUiState> = source
        .map { (settings, schedule, rows) -> buildState(settings, schedule, rows) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FitTrackUiState())

    init {
        viewModelScope.launch {
            source.collect { (settings, schedule, rows) ->
                val goal = settings.goalSteps ?: return@collect
                val historyStart = settings.historyStartEpochDay?.let { LocalDate.ofEpochDay(it) }
                val computed = StreakCalculator.longestStreak(
                    records = rows.map { it.toDayRecord() },
                    goal = goal,
                    historyStart = historyStart
                )
                if (computed > settings.longestStreak) {
                    try {
                        repository.raiseLongestStreak(computed)
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (error: Throwable) {
                        Log.e(TAG, "Failed to persist longest streak", error)
                    }
                }
            }
        }
    }

    fun completeSetup(goal: Int, schedule: WeeklySchedule) {
        viewModelScope.launch {
            if (!GoalChoices.isValid(goal)) return@launch
            if (!schedule.isComplete) return@launch
            persist("setup") { repository.saveSetup(goal, schedule, LocalDate.now()) }
        }
    }

    fun updateGoal(goal: Int) {
        viewModelScope.launch {
            if (!GoalChoices.isValid(goal)) return@launch
            persist("goal update") { repository.updateGoal(goal) }
        }
    }

    fun updateSchedule(schedule: WeeklySchedule) {
        viewModelScope.launch {
            if (!schedule.isComplete) return@launch
            persist("schedule update") { repository.updateSchedule(schedule) }
        }
    }

    fun setDayTypeOverride(date: LocalDate, dayType: DayType?) {
        viewModelScope.launch {
            persist("classification update") { repository.setDayTypeOverride(date, dayType) }
        }
    }

    fun onTrackingUnavailable() {
        viewModelScope.launch {
            markTrackingUnavailable(repository)
        }
    }

    private suspend fun persist(operation: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            Log.e(TAG, "Failed to persist $operation", error)
        }
    }

    private fun buildState(
        settings: AppSettings,
        schedule: WeeklySchedule,
        rows: List<DailyActivityEntity>
    ): FitTrackUiState {
        val goal = settings.goalSteps ?: 0
        val today = LocalDate.now()
        val historyStart = settings.historyStartEpochDay?.let { LocalDate.ofEpochDay(it) }
        val records = rows.map { it.toDayRecord() }
        val state = FitTrackStateBuilder.build(
            records = records,
            schedule = schedule,
            goal = goal,
            today = today,
            historyStart = historyStart,
            storedLongestStreak = settings.longestStreak
        )
        return FitTrackUiState(
            setupComplete = settings.setupComplete && settings.goalSteps != null,
            goal = settings.goalSteps,
            schedule = schedule,
            steps = state.steps,
            status = state.status,
            dayType = state.dayType,
            estimatedKcal = state.estimatedKcal,
            currentStreak = state.currentStreak,
            longestStreak = state.longestStreak,
            trackingStatus = state.trackingStatus,
            trackingStartedAt = settings.trackingStartedAt,
            historyStartEpochDay = settings.historyStartEpochDay,
            week = WeekPlan.build(
                today = today,
                goal = goal,
                schedule = schedule,
                historyStart = historyStart,
                records = records
            ),
            today = today
        )
    }

    companion object {
        private const val TAG = "FitTrack"
    }
}
