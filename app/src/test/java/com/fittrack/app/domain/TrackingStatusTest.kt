package com.fittrack.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TrackingStatusTest {
    @Test
    fun missingStatusTakesTheIncomingValue() {
        assertEquals(TrackingStatus.PARTIAL, TrackingStatus.merge(null, TrackingStatus.PARTIAL))
        assertEquals(TrackingStatus.NO_DATA, TrackingStatus.merge(null, TrackingStatus.NO_DATA))
    }

    @Test
    fun okKeepsAnExistingPartialDay() {
        assertEquals(TrackingStatus.PARTIAL, TrackingStatus.merge(TrackingStatus.PARTIAL, TrackingStatus.OK))
    }

    @Test
    fun partialKeepsAnExistingPartialDay() {
        assertEquals(TrackingStatus.PARTIAL, TrackingStatus.merge(TrackingStatus.PARTIAL, TrackingStatus.NO_DATA))
    }

    @Test
    fun okReplacesNoDataWhenTrackingIsLiveAgain() {
        assertEquals(TrackingStatus.OK, TrackingStatus.merge(TrackingStatus.NO_DATA, TrackingStatus.OK))
    }

    @Test
    fun partialReplacesNoDataBecauseDataWasObserved() {
        assertEquals(TrackingStatus.PARTIAL, TrackingStatus.merge(TrackingStatus.NO_DATA, TrackingStatus.PARTIAL))
    }

    @Test
    fun noDataReplacesOk() {
        assertEquals(TrackingStatus.NO_DATA, TrackingStatus.merge(TrackingStatus.OK, TrackingStatus.NO_DATA))
    }
}
