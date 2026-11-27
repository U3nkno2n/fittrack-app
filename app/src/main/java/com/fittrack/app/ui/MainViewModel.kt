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
import com.fittrack.app.domain.FitTrackDayState
import com.fittrack.app.domain.FitTrackStateBuilder
import com.fittrack.app.domain.GoalChoices
import com.fittrack.app.domain.StreakCalculator
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.tracking.markTrackingUnavailable
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: StepRepository = StepRepository(AppDatabase.get(application), SettingsStore(application)),
    private val clock: Clock = Clock.systemDefaultZone()
) : AndroidViewModel(application) {

    private val historicalDate = MutableStateFlow<LocalDate?>(null)

    private val exerciseTrackingBoundary = ExerciseTrackingBoundary(
        scope = viewModelScope,
        candidateEpochDay = currentDate().toEpochDay(),
        initialize = repository::setExerciseTrackingStartEpochDayIfAbsent,
        onFailure = { error -> Log.e(TAG, "Failed to initialize exercise tracking boundary", error) }
    )

    private val appData = combine(
        repository.settingsFlow,
        repository.scheduleFlow,
        repository.dailyRowsFlow,
        repository.exerciseCompletionRowsFlow
    ) { settings, schedule, rows, completionRows ->
        AppData(settings, schedule, rows, completionRows)
    }

    private val resolvedData = combineWithInitializedBoundary(
        source = appData,
        boundary = exerciseTrackingBoundary.values
    ) { data, boundary ->
        data to boundary
    }

    private val source = combine(resolvedData, historicalDate) { (data, boundary), requestedDate ->
        Triple(data, requestedDate, boundary)
    }

    val uiState: StateFlow<FitTrackUiState> = source
        .map { (data, requestedDate, boundary) -> buildState(data, requestedDate, boundary) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FitTrackUiState())

    init {
        viewModelScope.launch {
            resolvedData.collect { (data, exerciseTrackingStart) ->
                val settings = data.settings
                val goal = settings.goalSteps ?: return@collect
                val historyStart = settings.historyStartEpochDay?.let { LocalDate.ofEpochDay(it) }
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
        historicalDate.value = date
    }

    fun clearHistoricalDate() {
        historicalDate.value = null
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
        requestedDate: LocalDate?,
        exerciseTrackingStart: LocalDate
    ): FitTrackUiState {
        val settings = data.settings
        val goal = settings.goalSteps ?: 0
        val today = currentDate()
        val historyStart = settings.historyStartEpochDay?.let { LocalDate.ofEpochDay(it) }
        val records = buildRecords(data.rows, data.completionRows)
        val todayState = buildDayState(
            data = data,
            records = records,
            date = today,
            today = today,
            goal = goal,
            historyStart = historyStart,
            storedLongestStreak = settings.longestStreak,
            exerciseTrackingStart = exerciseTrackingStart
        )
        val historicalState = requestedDate?.let { date ->
            buildDayState(
                data = data,
                records = records,
                date = date,
                today = today,
                goal = goal,
                historyStart = historyStart,
                storedLongestStreak = settings.longestStreak,
                exerciseTrackingStart = exerciseTrackingStart
            )
        }
        val selectedState = historicalState ?: todayState
        return FitTrackUiState(
            setupComplete = settings.setupComplete && settings.goalSteps != null,
            goal = settings.goalSteps,
            schedule = data.schedule,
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
                schedule = data.schedule,
                historyStart = historyStart,
                records = records,
                exerciseTrackingStart = exerciseTrackingStart
            ),
            today = today,
            selectedDate = selectedState.date,
            workoutPlan = selectedState.workoutPlan,
            exerciseCompletion = selectedState.exerciseCompletion,
            canEditWorkout = selectedState.canEditWorkout,
            todayDay = todayState,
            historicalDay = historicalState
        )
    }

    private fun buildDayState(
        data: AppData,
        records: List<DayRecord>,
        date: LocalDate,
        today: LocalDate,
        goal: Int,
        historyStart: LocalDate?,
        storedLongestStreak: Int,
        exerciseTrackingStart: LocalDate
    ): FitTrackDayState = FitTrackStateBuilder.build(
        records = records,
        schedule = data.schedule,
        goal = goal,
        today = today,
        historyStart = historyStart,
        storedLongestStreak = storedLongestStreak,
        selectedDate = date,
        exerciseTrackingStart = exerciseTrackingStart
    )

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
                    exerciseCompletion = completion,
                    hasActivityRecord = false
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

internal class ExerciseTrackingBoundary(
    scope: CoroutineScope,
    candidateEpochDay: Long,
    initialize: suspend (Long) -> Long,
    private val onFailure: (Throwable) -> Unit = {}
) {
    private val initialized = scope.async {
        try {
            Result.success(LocalDate.ofEpochDay(initialize(candidateEpochDay)))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            onFailure(error)
            Result.failure(error)
        }
    }

    val values: Flow<LocalDate> = flow {
        val result = initialized.await()
        if (result.isSuccess) {
            emit(result.getOrThrow())
        }
    }
}

internal fun <T, R> combineWithInitializedBoundary(
    source: Flow<T>,
    boundary: Flow<LocalDate>,
    transform: suspend (T, LocalDate) -> R
): Flow<R> = combine(source, boundary, transform)
