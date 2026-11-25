package com.fittrack.app.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fittrack.app.data.AppDatabase
import com.fittrack.app.data.AppSettings
import com.fittrack.app.data.DailyActivityEntity
import com.fittrack.app.data.ExerciseCompletionEntity
import com.fittrack.app.data.SettingsStore
import com.fittrack.app.data.StepRepository
import com.fittrack.app.data.toDayRecord
import com.fittrack.app.data.toExerciseCompletion
import com.fittrack.app.domain.DayRecord
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseCompletion
import com.fittrack.app.domain.FitTrackStateBuilder
import com.fittrack.app.domain.GoalChoices
import com.fittrack.app.domain.StreakCalculator
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.tracking.markTrackingUnavailable
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: StepRepository = StepRepository(AppDatabase.get(application), SettingsStore(application)),
    private val clock: Clock = Clock.systemDefaultZone()
) : AndroidViewModel(application) {

    private val selectedDate = MutableStateFlow<LocalDate?>(null)

    private val appData = combine(
        repository.settingsFlow,
        repository.scheduleFlow,
        repository.dailyRowsFlow,
        repository.exerciseCompletionRowsFlow
    ) { settings, schedule, rows, completionRows ->
        AppData(settings, schedule, rows, completionRows)
    }

    private val source = combine(appData, selectedDate) { data, requestedDate ->
        data to requestedDate
    }

    val uiState: StateFlow<FitTrackUiState> = source
        .map { (data, requestedDate) -> buildState(data, requestedDate) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FitTrackUiState())

    init {
        viewModelScope.launch {
            persist("exercise tracking boundary") {
                repository.setExerciseTrackingStartEpochDayIfAbsent(currentDate().toEpochDay())
            }
        }
        viewModelScope.launch {
            source.collect { (data, _) ->
                val settings = data.settings
                val goal = settings.goalSteps ?: return@collect
                val historyStart = settings.historyStartEpochDay?.let { LocalDate.ofEpochDay(it) }
                val exerciseTrackingStart = settings.exerciseTrackingStartEpochDay?.let {
                    LocalDate.ofEpochDay(it)
                }
                val computed = StreakCalculator.longestStreak(
                    records = buildRecords(data.rows, data.completionRows),
                    goal = goal,
                    today = currentDate(),
                    historyStart = historyStart,
                    schedule = data.schedule,
                    exerciseTrackingStart = exerciseTrackingStart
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
            persist("setup") { repository.saveSetup(goal, schedule, currentDate()) }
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

    fun selectDate(date: LocalDate) {
        selectedDate.value = date
    }

    fun setExerciseCompleted(date: LocalDate, exerciseId: String, completed: Boolean) {
        viewModelScope.launch {
            val settings = repository.settingsFlow.first()
            val historyStart = settings.historyStartEpochDay?.let { LocalDate.ofEpochDay(it) }
            val today = currentDate()
            if (historyStart == null || date.isBefore(historyStart) || date.isAfter(today)) {
                return@launch
            }
            persist("exercise completion") {
                repository.setExerciseCompleted(date, exerciseId, completed)
            }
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
        data: AppData,
        requestedDate: LocalDate?
    ): FitTrackUiState {
        val settings = data.settings
        val goal = settings.goalSteps ?: 0
        val today = currentDate()
        val selected = requestedDate ?: today
        val historyStart = settings.historyStartEpochDay?.let { LocalDate.ofEpochDay(it) }
        val exerciseTrackingStart = settings.exerciseTrackingStartEpochDay?.let {
            LocalDate.ofEpochDay(it)
        }
        val records = buildRecords(data.rows, data.completionRows)
        val state = FitTrackStateBuilder.build(
            records = records,
            schedule = data.schedule,
            goal = goal,
            today = today,
            historyStart = historyStart,
            storedLongestStreak = settings.longestStreak,
            selectedDate = selected,
            exerciseTrackingStart = exerciseTrackingStart
        )
        val canEditWorkout = state.workoutPlan.requiresExercises &&
            historyStart != null &&
            !selected.isBefore(historyStart) &&
            !selected.isAfter(today)
        return FitTrackUiState(
            setupComplete = settings.setupComplete && settings.goalSteps != null,
            goal = settings.goalSteps,
            schedule = data.schedule,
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
                schedule = data.schedule,
                historyStart = historyStart,
                records = records,
                exerciseTrackingStart = exerciseTrackingStart
            ),
            today = today,
            selectedDate = selected,
            workoutPlan = state.workoutPlan,
            exerciseCompletion = state.exerciseCompletion,
            canEditWorkout = canEditWorkout
        )
    }

    private fun buildRecords(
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
                    exerciseCompletion = completion
                )
            }
        }
    }

    private fun currentDate(): LocalDate = LocalDate.now(clock)

    private data class AppData(
        val settings: AppSettings,
        val schedule: WeeklySchedule,
        val rows: List<DailyActivityEntity>,
        val completionRows: List<ExerciseCompletionEntity>
    )

    companion object {
        private const val TAG = "FitTrack"
    }
}
