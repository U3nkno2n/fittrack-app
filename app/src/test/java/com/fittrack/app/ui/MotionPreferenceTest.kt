package com.fittrack.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionPreferenceTest {
    @Test
    fun animationsAreDisabledWhenTheSystemScaleIsZero() {
        assertFalse(MotionPreference.shouldAnimate(0f))
    }

    @Test
    fun animationsStayEnabledForPartialAndFullScales() {
        assertTrue(MotionPreference.shouldAnimate(0.5f))
        assertTrue(MotionPreference.shouldAnimate(1f))
        assertTrue(MotionPreference.shouldAnimate(10f))
    }
}
