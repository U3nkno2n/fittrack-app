package com.fittrack.app.tracking

import java.time.LocalDate
import java.time.ZoneId
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StepEventProcessorTest {
    private val zone = ZoneId.systemDefault()
    private val day = LocalDate.of(2026, 11, 22)
    private val baseWallMs = day.atStartOfDay(zone).plusHours(12).toInstant().toEpochMilli()
    private val expectedDay = day.toEpochDay()

    private class FakeStore : StepStore {
        var snapshot: SensorSnapshot? = null
        var failuresBeforeSuccess = 0
        var attempts = 0
        var overlapDetected = false
        val applied = mutableListOf<Pair<StepDecision, Float>>()
        private var openLoads = 0

        override suspend fun loadSnapshot(): SensorSnapshot? {
            openLoads += 1
            if (openLoads > 1) overlapDetected = true
            return snapshot
        }

        override suspend fun applyDecision(decision: StepDecision, snapshot: SensorSnapshot) {
            attempts += 1
            yield()
            if (failuresBeforeSuccess > 0) {
                failuresBeforeSuccess -= 1
                openLoads -= 1
                error("store failure")
            }
            applied += decision to snapshot.lastRawCounter
            this.snapshot = snapshot
            openLoads -= 1
        }
    }

    private fun processor(
        scope: CoroutineScope,
        store: StepStore,
        onError: (Throwable) -> Unit = {}
    ) = StepEventProcessor(
        scope = scope,
        store = store,
        wallClock = { baseWallMs },
        monoClock = { 0L },
        onError = onError
    )

    @Test
    fun readingsAreAppliedInOrderWithoutDuplicatedDeltas() = runTest {
        val store = FakeStore()
        val processor = processor(backgroundScope, store)

        processor.submit(100f, 1_000_000_000L)
        processor.submit(110f, 2_000_000_000L)
        processor.submit(125f, 3_000_000_000L)
        runCurrent()

        assertEquals(
            listOf(
                StepDecision.EstablishBaseline,
                StepDecision.Count(expectedDay, 10),
                StepDecision.Count(expectedDay, 15)
            ),
            store.applied.map { it.first }
        )
        assertEquals(25, store.applied.sumOf { (decision, _) -> (decision as? StepDecision.Count)?.delta ?: 0 })
        assertFalse(store.overlapDetected)
    }

    @Test
    fun storeIsNeverWrittenConcurrently() = runTest {
        val store = FakeStore()
        val processor = processor(backgroundScope, store)

        repeat(10) { index ->
            processor.submit(100f + index, (index + 1) * 1_000_000_000L)
        }
        runCurrent()

        assertEquals(10, store.applied.size)
        assertFalse(store.overlapDetected)
    }

    @Test
    fun submissionsFromManyThreadsAreCountedAgainstTheLatestBaseline() = runTest {
        val store = FakeStore()
        val processor = processor(backgroundScope, store)

        val workers = (0 until 4).map { worker ->
            thread {
                repeat(25) { index ->
                    processor.submit(1000f + worker * 25 + index, 1_000_000_000L)
                }
            }
        }
        workers.forEach { it.join() }
        runCurrent()

        assertEquals(100, store.applied.size)
        assertFalse(store.overlapDetected)
        val counters = store.applied.map { it.second }
        store.applied.forEachIndexed { index, entry ->
            val decision = entry.first
            if (decision is StepDecision.Count && index > 0) {
                assertEquals((counters[index] - counters[index - 1]).toInt(), decision.delta)
            }
        }
        assertTrue(store.applied.sumOf { (decision, _) -> (decision as? StepDecision.Count)?.delta ?: 0 } > 0)
    }

    @Test
    fun counterDecreaseRebasesInsteadOfCounting() = runTest {
        val store = FakeStore()
        val processor = processor(backgroundScope, store)

        processor.submit(500f, 1_000_000_000L)
        processor.submit(12f, 2_000_000_000L)
        runCurrent()

        assertEquals(
            listOf(StepDecision.EstablishBaseline, StepDecision.Rebase(expectedDay)),
            store.applied.map { it.first }
        )
    }

    @Test
    fun repeatedCounterIsIgnored() = runTest {
        val store = FakeStore()
        val processor = processor(backgroundScope, store)

        processor.submit(100f, 1_000_000_000L)
        processor.submit(100f, 2_000_000_000L)
        runCurrent()

        assertEquals(listOf(StepDecision.EstablishBaseline), store.applied.map { it.first })
        assertEquals(1, store.attempts)
    }

    @Test
    fun storeFailureIsReportedAndProcessingContinues() = runTest {
        val store = FakeStore()
        store.failuresBeforeSuccess = 1
        val errors = mutableListOf<Throwable>()
        val processor = processor(backgroundScope, store, onError = { errors += it })

        processor.submit(100f, 1_000_000_000L)
        processor.submit(110f, 2_000_000_000L)
        runCurrent()

        assertEquals(1, errors.size)
        assertEquals(2, store.attempts)
        assertEquals(StepDecision.EstablishBaseline, store.applied.last().first)
    }
}
