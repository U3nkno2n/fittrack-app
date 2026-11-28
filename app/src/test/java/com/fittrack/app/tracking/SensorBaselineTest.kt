package com.fittrack.app.tracking

import org.junit.Assert.assertEquals
import org.junit.Test

class SensorBaselineTest {
    private val currentDeviceId = "device-a"
    private val elapsedRealtimeNs = 10_000_000_000L

    @Test
    fun baselineFromTheSameDeviceIsTrusted() {
        assertEquals(
            BaselineDecision.TRUST,
            SensorBaseline.decide("device-a", currentDeviceId, 1_000_000_000L, elapsedRealtimeNs)
        )
    }

    @Test
    fun baselineFromAnotherDeviceIsDiscarded() {
        assertEquals(
            BaselineDecision.DISCARD_FOREIGN_DEVICE,
            SensorBaseline.decide("device-b", currentDeviceId, 1_000_000_000L, elapsedRealtimeNs)
        )
    }

    @Test
    fun baselineWithoutFingerprintIsTrusted() {
        assertEquals(
            BaselineDecision.TRUST,
            SensorBaseline.decide(null, currentDeviceId, 1_000_000_000L, elapsedRealtimeNs)
        )
    }

    @Test
    fun baselineFromAPreviousBootIsDiscarded() {
        assertEquals(
            BaselineDecision.DISCARD_PREVIOUS_BOOT,
            SensorBaseline.decide("device-a", currentDeviceId, 20_000_000_000L, elapsedRealtimeNs)
        )
    }

    @Test
    fun aForeignDeviceIsReportedBeforeAPreviousBoot() {
        assertEquals(
            BaselineDecision.DISCARD_FOREIGN_DEVICE,
            SensorBaseline.decide("device-b", currentDeviceId, 20_000_000_000L, elapsedRealtimeNs)
        )
    }

    @Test
    fun baselineFromTheCurrentBootIsTrusted() {
        assertEquals(
            BaselineDecision.TRUST,
            SensorBaseline.decide("device-a", currentDeviceId, 9_000_000_000L, elapsedRealtimeNs)
        )
    }
}
