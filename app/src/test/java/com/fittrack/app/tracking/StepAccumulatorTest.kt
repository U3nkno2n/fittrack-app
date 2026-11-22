package com.fittrack.app.tracking

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class StepAccumulatorTest {
    private val zone = ZoneId.of("UTC")
    private val day = LocalDate.of(2026, 11, 22)
    private val noonMs = day.atStartOfDay(zone).plusHours(12).toInstant().toEpochMilli()

    private fun snapshot(counter: Float, monoNs: Long = 1_000_000_000L, wallMs: Long = noonMs) = SensorSnapshot(
        epochId = 7L,
        lastRawCounter = counter,
        lastEventMonoNs = monoNs,
        lastEventWallMs = wallMs,
        anchorMonoNs = monoNs,
        anchorWallMs = wallMs,
        zoneId = zone.id,
        lastSyncAt = wallMs
    )

    @Test
    fun firstReadingEstablishesBaseline() {
        val decision = StepAccumulator.decide(null, 100f, 1_000_000_000L, noonMs, zone)
        assertEquals(StepDecision.EstablishBaseline, decision)
    }

    @Test
    fun deltaIsCountedAgainstTheEventDay() {
        val previous = snapshot(100f)
        val decision = StepAccumulator.decide(previous, 150f, 2_000_000_000L, noonMs, zone)
        assertEquals(StepDecision.Count(day.toEpochDay(), 50), decision)
    }

    @Test
    fun counterDecreaseRebasesAndReportsPreviousDay() {
        val previous = snapshot(500f)
        val decision = StepAccumulator.decide(previous, 12f, 2_000_000_000L, noonMs, zone)
        assertEquals(StepDecision.Rebase(day.toEpochDay()), decision)
    }

    @Test
    fun monotonicRegressionRebases() {
        val previous = snapshot(100f, monoNs = 5_000_000_000L)
        val decision = StepAccumulator.decide(previous, 120f, 1_000_000_000L, noonMs, zone)
        assertEquals(StepDecision.Rebase(day.toEpochDay()), decision)
    }

    @Test
    fun unchangedCounterIsIgnored() {
        val previous = snapshot(100f)
        val decision = StepAccumulator.decide(previous, 100f, 2_000_000_000L, noonMs, zone)
        assertEquals(StepDecision.Ignore, decision)
    }

    @Test
    fun readingAfterMidnightBelongsToTheNextDay() {
        val previous = snapshot(100f)
        val afterMidnight = day.plusDays(1).atStartOfDay(zone).plusMinutes(2).toInstant().toEpochMilli()
        val decision = StepAccumulator.decide(previous, 110f, 2_000_000_000L, afterMidnight, zone)
        assertEquals(StepDecision.Count(day.plusDays(1).toEpochDay(), 10), decision)
    }
}
