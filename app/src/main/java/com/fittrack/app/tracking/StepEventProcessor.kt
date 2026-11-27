package com.fittrack.app.tracking

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

data class StepReading(val counter: Float, val eventTimeNs: Long)

interface StepStore {
    suspend fun loadSnapshot(): SensorSnapshot?

    suspend fun applyDecision(decision: StepDecision, snapshot: SensorSnapshot)
}

class StepEventProcessor(
    private val scope: CoroutineScope,
    private val store: StepStore,
    private val wallClock: () -> Long = System::currentTimeMillis,
    private val monoClock: () -> Long = { SystemClock.elapsedRealtimeNanos() },
    private val onError: (Throwable) -> Unit = {}
) {
    private val readings = Channel<StepReading>(Channel.UNLIMITED)
    private var timeBase = TimeBase(monoClock(), wallClock())

    init {
        scope.launch {
            for (reading in readings) {
                try {
                    process(reading)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Throwable) {
                    onError(error)
                }
            }
        }
    }

    fun submit(counter: Float, eventTimeNs: Long) {
        readings.trySend(StepReading(counter, eventTimeNs))
    }

    fun close() {
        readings.close()
    }

    private suspend fun process(reading: StepReading) {
        val previous = store.loadSnapshot()
        val wallMs = timeBase.wallMsOf(reading.eventTimeNs)
        val decision = StepAccumulator.decide(previous, reading.counter, reading.eventTimeNs, wallMs)
        if (decision is StepDecision.Ignore) return
        val snapshot = SensorSnapshot(
            epochId = if (previous == null || decision is StepDecision.Rebase) {
                wallClock()
            } else {
                previous.epochId
            },
            lastRawCounter = reading.counter,
            lastEventMonoNs = reading.eventTimeNs,
            lastEventWallMs = wallMs,
            anchorMonoNs = timeBase.anchorMonoNs,
            anchorWallMs = timeBase.anchorWallMs,
            zoneId = Attribution.currentZoneId(),
            lastSyncAt = wallClock()
        )
        store.applyDecision(decision, snapshot)
        timeBase = TimeBase(monoClock(), wallClock())
    }
}
