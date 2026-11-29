package com.fittrack.app.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.fittrack.app.data.AppDatabase
import com.fittrack.app.data.StepRepository
import com.fittrack.app.data.TestEnvironment
import com.fittrack.app.data.TestSettingsStore
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.WeeklySchedule
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoricalNavigationTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val databaseName = "historical_navigation.db"
    private val settingsName = "historical_navigation.preferences_pb"
    private val today = LocalDate.of(2026, 11, 25)
    private val historicalDate = LocalDate.of(2026, 11, 24)
    private lateinit var database: AppDatabase
    private lateinit var settingsHolder: TestSettingsStore
    private lateinit var repository: StepRepository
    private lateinit var viewModelStore: ViewModelStore

    private companion object {
        const val STATE_TIMEOUT_MILLIS = 20_000L
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        runBlocking {
            TestEnvironment.deleteDatabase(context, databaseName)
            database = TestEnvironment.database(context, databaseName)
            settingsHolder = TestEnvironment.settings(context, settingsName)
            repository = StepRepository(database, settingsHolder.store)
            viewModelStore = ViewModelStore()
            settingsHolder.store.setGoal(8_000)
            settingsHolder.store.setSetupComplete(true)
            settingsHolder.store.setHistoryStartEpochDayIfAbsent(today.minusDays(7).toEpochDay())
            settingsHolder.store.setExerciseTrackingStartEpochDayIfAbsent(today.toEpochDay())
        }
    }

    @After
    fun tearDown() = runBlocking {
        try {
            viewModelStore.clear()
            database.close()
            settingsHolder.release()
            TestEnvironment.deleteDatabase(context, databaseName)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun selectingHistoricalDateKeepsTodaySnapshotIndependent() = runBlocking {
        repository.addSteps(today.toEpochDay(), 8_000)
        repository.addSteps(historicalDate.toEpochDay(), 4_321)
        val viewModel = createViewModel()

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state ->
                state.todayDay?.date == today && state.todayDay.steps == 8_000
            }
        }

        viewModel.selectDate(historicalDate)

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state -> state.historicalDay?.date == historicalDate }
        }
        val state = viewModel.uiState.value
        assertEquals(4_321, state.historicalDay?.steps)
        assertEquals(8_000, state.todayDay?.steps)
        assertEquals(today, state.todayDay?.date)

        viewModel.selectDate(historicalDate.minusDays(1))

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state ->
                state.historicalDay?.date == historicalDate.minusDays(1)
            }
        }
        assertEquals(8_000, viewModel.uiState.value.todayDay?.steps)
        assertEquals(today, viewModel.uiState.value.todayDay?.date)
    }

    @Test
    fun openingHistoricalDateDoesNotTouchRecordsOrStoredLongestStreak() = runBlocking {
        repository.addSteps(today.toEpochDay(), 8_000)
        settingsHolder.store.raiseLongestStreak(5)
        val viewModel = createViewModel()

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state -> state.todayDay?.date == today }
        }
        val rowsBefore = database.dailyActivityDao().observeAll().first()
        val streakBefore = settingsHolder.store.current().longestStreak

        viewModel.selectDate(historicalDate)

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state -> state.historicalDay?.date == historicalDate }
        }
        assertEquals(rowsBefore, database.dailyActivityDao().observeAll().first())
        assertEquals(streakBefore, settingsHolder.store.current().longestStreak)
    }

    @Test
    fun historicalExerciseCompletionWritesOnlyToTheSelectedDate() = runBlocking {
        val exerciseDate = LocalDate.of(2026, 11, 23)
        repository.updateSchedule(schedule())
        val viewModel = createViewModel()

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state -> state.todayDay?.date == today }
        }
        viewModel.selectDate(exerciseDate)

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state -> state.historicalDay?.date == exerciseDate }
        }
        assertTrue(viewModel.uiState.value.historicalDay?.canEditWorkout == true)

        viewModel.setExerciseCompleted(exerciseDate, "Push-ups", true)

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state ->
                state.historicalDay?.exerciseCompletion?.states?.get("Push-ups") == true
            }
        }
        val completions = database.exerciseCompletionDao().getByDay(exerciseDate.toEpochDay())
        assertEquals(1, completions.size)
        assertEquals(true, completions.first().completed)
        assertTrue(database.exerciseCompletionDao().getByDay(today.toEpochDay()).isEmpty())
    }

    @Test
    fun futureDatesRemainReadOnly() = runBlocking {
        val viewModel = createViewModel()
        val future = today.plusDays(1)

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state -> state.todayDay?.date == today }
        }
        viewModel.selectDate(future)

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state -> state.historicalDay?.date == future }
        }
        assertFalse(viewModel.uiState.value.historicalDay?.canEditWorkout == true)
    }

    private fun createViewModel(): MainViewModel {
        val application = context.applicationContext as Application
        val clock = Clock.fixed(Instant.parse("2026-11-25T10:00:00Z"), ZoneOffset.UTC)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                MainViewModel(application, repository, clock) as T
        }
        return ViewModelProvider(viewModelStore, factory).get(MainViewModel::class.java)
    }

    private fun schedule(): WeeklySchedule = WeeklySchedule.EMPTY
        .withType(1, DayType.EXERCISE)
        .withType(2, DayType.REST)
        .withType(3, DayType.REST)
        .withType(4, DayType.REST)
        .withType(5, DayType.REST)
        .withType(6, DayType.REST)
        .withType(7, DayType.REST)
}
