package com.fittrack.app.tracking

import java.time.ZoneId

data class SensorSnapshot(
    val epochId: Long,
    val lastRawCounter: Float,
    val lastEventMonoNs: Long,
    val lastEventWallMs: Long,
    val anchorMonoNs: Long,
    val anchorWallMs: Long,
    val zoneId: String,
    val lastSyncAt: Long
)

sealed interface StepDecision {
    data object EstablishBaseline : StepDecision

    data class Rebase(val affectedDay: Long?) : StepDecision

    data class Count(val day: Long, val delta: Int) : StepDecision

    data object Ignore : StepDecision
}

object StepAccumulator {
    fun decide(
        previous: SensorSnapshot?,
        counter: Float,
        eventTimeNs: Long,
        wallMs: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): StepDecision {
        if (previous == null) return StepDecision.EstablishBaseline
        if (counter < previous.lastRawCounter || eventTimeNs < previous.lastEventMonoNs) {
            return StepDecision.Rebase(Attribution.epochDayOf(previous.lastEventWallMs, zone))
        }
        val delta = counter - previous.lastRawCounter
        if (delta <= 0f) return StepDecision.Ignore
        return StepDecision.Count(Attribution.epochDayOf(wallMs, zone), delta.toInt())
    }
}
