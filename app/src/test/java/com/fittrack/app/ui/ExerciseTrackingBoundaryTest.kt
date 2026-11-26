package com.fittrack.app.ui

import com.fittrack.app.domain.DayRecord
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.StreakCalculator
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseTrackingBoundaryTest {
    private val today = LocalDate.of(2026, 11, 25)
    private val goal = 8_000
    private val historyStart = today.minusDays(2)
    private val schedule = WeeklySchedule.EMPTY.withType(today.dayOfWeek.value, DayType.EXERCISE)

    @Test
    fun longestStreakUpdateWaitsForBoundaryAndUsesInitializedRules() = runTest {
        val initialization = CompletableDeferred<Long>()
        var initializationCalls = 0
        val boundary = ExerciseTrackingBoundary(
            scope = backgroundScope,
            candidateEpochDay = today.toEpochDay(),
            initialize = {
                initializationCalls++
                initialization.await()
            }
        )
        val records = MutableStateFlow(
            listOf(
                DayRecord(
                    date = today,
                    steps = goal,
                    trackingStatus = TrackingStatus.OK
                )
            )
        )
        val highWaterUpdates = mutableListOf<Int>()
        val collection = backgroundScope.launch {
            combineWithInitializedBoundary(records, boundary.values) { currentRecords, boundaryDate ->
                val computed = StreakCalculator.longestStreak(
                    records = currentRecords,
                    goal = goal,
                    today = today,
                    historyStart = historyStart,
                    schedule = schedule,
                    exerciseTrackingStart = boundaryDate
                )
                highWaterUpdates += computed
                computed
            }.collect()
        }

        runCurrent()
        assertEquals(1, initializationCalls)
        assertTrue(highWaterUpdates.isEmpty())

        initialization.complete(today.toEpochDay())
        runCurrent()

        assertEquals(listOf(0), highWaterUpdates)
        collection.cancel()
    }

    @Test
    fun boundaryInitializationRunsOnceAndUsesTheResolvedValue() = runTest {
        val existingBoundary = today.minusDays(7).toEpochDay()
        var initializationCalls = 0
        val boundary = ExerciseTrackingBoundary(
            scope = backgroundScope,
            candidateEpochDay = today.toEpochDay(),
            initialize = {
                initializationCalls++
                existingBoundary
            }
        )
        val first = backgroundScope.async { boundary.values.first() }
        val second = backgroundScope.async { boundary.values.first() }

        assertEquals(LocalDate.ofEpochDay(existingBoundary), first.await())
        assertEquals(LocalDate.ofEpochDay(existingBoundary), second.await())
        assertEquals(1, initializationCalls)
    }

    @Test
    fun failedBoundaryInitializationDoesNotCalculateLongestStreak() = runTest {
        var initializationFailures = 0
        val boundary = ExerciseTrackingBoundary(
            scope = backgroundScope,
            candidateEpochDay = today.toEpochDay(),
            initialize = { error("Initialization failed") },
            onFailure = { initializationFailures++ }
        )
        val records = MutableStateFlow(
            listOf(
                DayRecord(
                    date = today,
                    steps = goal,
                    trackingStatus = TrackingStatus.OK
                )
            )
        )
        val highWaterUpdates = mutableListOf<Int>()
        val collection = backgroundScope.launch {
            runCatching {
                combineWithInitializedBoundary(records, boundary.values) { _, _ ->
                    highWaterUpdates += 1
                }.collect()
            }
        }

        runCurrent()

        assertEquals(1, initializationFailures)
        assertTrue(highWaterUpdates.isEmpty())
        collection.cancel()
    }

    @Test
    fun initializedBoundaryKeepsPreBoundaryHistoryStepOnly() {
        val legacyDate = today.minusDays(1)
        val records = listOf(
            DayRecord(
                date = legacyDate,
                steps = goal,
                trackingStatus = TrackingStatus.OK
            )
        )

        val longest = StreakCalculator.longestStreak(
            records = records,
            goal = goal,
            today = today,
            historyStart = historyStart,
            schedule = schedule,
            exerciseTrackingStart = today
        )

        assertEquals(1, longest)
    }
}
