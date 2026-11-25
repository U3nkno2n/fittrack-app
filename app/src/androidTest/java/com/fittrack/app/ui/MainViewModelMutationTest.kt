package com.fittrack.app.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fittrack.app.data.AppDatabase
import com.fittrack.app.data.StepRepository
import com.fittrack.app.data.TestEnvironment
import com.fittrack.app.data.TestSettingsStore
import com.fittrack.app.domain.BodyweightWorkoutSchedule
import com.fittrack.app.domain.DayStatus
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.WeeklySchedule
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainViewModelMutationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseName = "m5_view_model_mutations.db"
    private val settingsName = "m5_view_model_mutations.preferences_pb"
    private lateinit var database: AppDatabase
    private lateinit var settingsHolder: TestSettingsStore
    private lateinit var viewModelStore: ViewModelStore

    @Before
    fun setUp() {
        TestEnvironment.deleteDatabase(context, databaseName)
        database = TestEnvironment.database(context, databaseName)
        settingsHolder = TestEnvironment.settings(context, settingsName)
        viewModelStore = ViewModelStore()
    }

    @After
    fun tearDown() = runBlocking {
        viewModelStore.clear()
        database.close()
        settingsHolder.release()
        TestEnvironment.deleteDatabase(context, databaseName)
    }

    @Test
    fun mutationMethodsUpdateUiStateAndStorage() = runBlocking {
        val repository = StepRepository(database, settingsHolder.store)
        val application = context.applicationContext as Application
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                MainViewModel(application, repository) as T
        }
        val viewModel = ViewModelProvider(viewModelStore, factory).get(MainViewModel::class.java)
        val schedule = completeSchedule()
        val date = LocalDate.now()

        viewModel.updateGoal(6_000)
        viewModel.updateSchedule(schedule)
        viewModel.setDayTypeOverride(date, DayType.REST)

        withTimeout(5_000) {
            viewModel.uiState.first { state ->
                state.goal == 6_000 &&
                    state.schedule == schedule &&
                    state.week.any { it.date == date && it.hasOverride && it.dayType == DayType.REST }
            }
        }
        assertEquals(6_000, settingsHolder.store.current().goalSteps)
        assertEquals(schedule, repository.scheduleFlow.first())
        assertEquals(
            DayType.REST.name,
            database.dailyActivityDao().getByDay(date.toEpochDay())?.dayTypeOverride
        )

        viewModel.setDayTypeOverride(date, null)

        withTimeout(5_000) {
            viewModel.uiState.first { state ->
                state.week.first { it.date == date }.let {
                    !it.hasOverride && it.dayType == DayType.EXERCISE
                }
            }
        }
        assertNull(database.dailyActivityDao().getByDay(date.toEpochDay())?.dayTypeOverride)
    }

    @Test
    fun exerciseCompletionIsPersistedForTheSelectedCalendarDate() = runBlocking {
        val repository = StepRepository(database, settingsHolder.store)
        val application = context.applicationContext as Application
        val date = LocalDate.of(2026, 11, 23)
        val clock = Clock.fixed(Instant.parse("2026-11-23T10:00:00Z"), ZoneOffset.UTC)
        settingsHolder.store.setGoal(8_000)
        settingsHolder.store.setSetupComplete(true)
        settingsHolder.store.setHistoryStartEpochDayIfAbsent(date.toEpochDay())
        settingsHolder.store.setExerciseTrackingStartEpochDayIfAbsent(date.toEpochDay())
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                MainViewModel(application, repository, clock) as T
        }
        val viewModel = ViewModelProvider(viewModelStore, factory).get(MainViewModel::class.java)

        withTimeout(5_000) {
            viewModel.uiState.first { state ->
                state.goal == 8_000 && state.selectedDate == date
            }
        }

        viewModel.setExerciseCompleted(date, "Push-ups", true)

        withTimeout(5_000) {
            viewModel.uiState.first { state ->
                state.exerciseCompletion.states["Push-ups"] == true
            }
        }
        assertEquals(
            true,
            database.exerciseCompletionDao().getByDay(date.toEpochDay()).first().completed
        )

        viewModel.selectDate(date.plusDays(1))

        withTimeout(5_000) {
            viewModel.uiState.first { state ->
                state.selectedDate == date.plusDays(1) && state.exerciseCompletion.isEmpty
            }
        }
    }

    @Test
    fun exerciseDayCompletesOnlyAfterTheGoalAndEveryExercise() = runBlocking {
        val repository = StepRepository(database, settingsHolder.store)
        val application = context.applicationContext as Application
        val date = LocalDate.of(2026, 11, 23)
        val clock = Clock.fixed(Instant.parse("2026-11-23T10:00:00Z"), ZoneOffset.UTC)
        settingsHolder.store.setGoal(8_000)
        settingsHolder.store.setSetupComplete(true)
        settingsHolder.store.setHistoryStartEpochDayIfAbsent(date.toEpochDay())
        settingsHolder.store.setExerciseTrackingStartEpochDayIfAbsent(date.toEpochDay())
        repository.addSteps(date.toEpochDay(), 8_000)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                MainViewModel(application, repository, clock) as T
        }
        val viewModel = ViewModelProvider(viewModelStore, factory).get(MainViewModel::class.java)

        withTimeout(5_000) {
            viewModel.uiState.first { state ->
                state.goal == 8_000 && state.status == DayStatus.PENDING
            }
        }

        BodyweightWorkoutSchedule.forDay(date.dayOfWeek).exercises.forEach { exercise ->
            viewModel.setExerciseCompleted(date, exercise.id, true)
        }

        withTimeout(5_000) {
            viewModel.uiState.first { state ->
                state.status == DayStatus.COMPLETED &&
                    state.exerciseCompletion.completedCount(
                        BodyweightWorkoutSchedule.forDay(date.dayOfWeek).exercises
                    ) == 5
            }
        }
        assertEquals(1, viewModel.uiState.value.currentStreak)
    }

    private fun completeSchedule(): WeeklySchedule =
        (1..7).fold(WeeklySchedule.EMPTY) { schedule, day ->
            schedule.withType(day, DayType.EXERCISE)
        }
}
