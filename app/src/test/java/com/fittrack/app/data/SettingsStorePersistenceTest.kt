package com.fittrack.app.data

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsStorePersistenceTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val settingsName = "m4_settings_persistence.preferences_pb"

    @Test
    fun goalAndSetupStateSurviveAStoreRestart() = runBlocking {
        val first = TestEnvironment.settings(context, settingsName)
        first.store.setGoal(10_000)
        first.store.setSetupComplete(true)
        first.store.setHistoryStartEpochDayIfAbsent(20_779L)
        first.store.setTrackingStartedAtIfAbsent(1_795_356_749_121L)
        first.release()

        val restarted = TestEnvironment.settings(context, settingsName, reset = false)
        val settings = restarted.store.current()
        assertEquals(10_000, settings.goalSteps)
        assertTrue(settings.setupComplete)
        assertEquals(20_779L, settings.historyStartEpochDay)
        assertEquals(1_795_356_749_121L, settings.trackingStartedAt)
        restarted.release()
    }

    @Test
    fun longestStreakNeverDecreases() = runBlocking {
        val store = TestEnvironment.settings(context, settingsName)
        store.store.raiseLongestStreak(5)
        store.store.raiseLongestStreak(3)
        assertEquals(5, store.store.current().longestStreak)
        store.store.raiseLongestStreak(9)
        assertEquals(9, store.store.current().longestStreak)
        store.release()
    }

    @Test
    fun longestStreakHighWaterMarkSurvivesAStoreRestart() = runBlocking {
        val first = TestEnvironment.settings(context, settingsName)
        first.store.raiseLongestStreak(7)
        first.release()

        val restarted = TestEnvironment.settings(context, settingsName, reset = false)
        assertEquals(7, restarted.store.current().longestStreak)
        restarted.store.raiseLongestStreak(2)
        assertEquals(7, restarted.store.current().longestStreak)
        restarted.release()
    }

    @Test
    fun historyAndTrackingStartAreWrittenOnlyOnce() = runBlocking {
        val store = TestEnvironment.settings(context, settingsName)
        store.store.setHistoryStartEpochDayIfAbsent(100L)
        store.store.setHistoryStartEpochDayIfAbsent(200L)
        store.store.setTrackingStartedAtIfAbsent(300L)
        store.store.setTrackingStartedAtIfAbsent(400L)
        store.store.setExerciseTrackingStartEpochDayIfAbsent(500L)
        store.store.setExerciseTrackingStartEpochDayIfAbsent(600L)
        val settings = store.store.current()
        assertEquals(100L, settings.historyStartEpochDay)
        assertEquals(300L, settings.trackingStartedAt)
        assertEquals(500L, settings.exerciseTrackingStartEpochDay)
        store.release()
    }

    @Test
    fun aFreshStoreStartsWithoutValues() = runBlocking {
        val store = TestEnvironment.settings(context, settingsName)
        val settings = store.store.current()
        assertNull(settings.goalSteps)
        assertEquals(0, settings.longestStreak)
        assertNull(settings.historyStartEpochDay)
        assertNull(settings.trackingStartedAt)
        assertNull(settings.exerciseTrackingStartEpochDay)
        store.release()
    }
}
