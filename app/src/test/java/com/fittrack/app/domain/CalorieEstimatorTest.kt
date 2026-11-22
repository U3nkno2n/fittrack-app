package com.fittrack.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class CalorieEstimatorTest {
    @Test
    fun elevenThousandStepsIsAboutThreeHundredEightyFiveKcal() {
        assertEquals(385.0, CalorieEstimator.estimateKcal(11_000), 0.0001)
        assertEquals(385, CalorieEstimator.estimatedKcal(11_000))
        assertEquals("≈ 385 kcal", CalorieEstimator.estimatedKcalLabel(11_000))
    }

    @Test
    fun noStepsMeansNoCalories() {
        assertEquals(0.0, CalorieEstimator.estimateKcal(0), 0.0001)
        assertEquals("≈ 0 kcal", CalorieEstimator.estimatedKcalLabel(0))
    }

    @Test
    fun thousandStepsIsThirtyFiveKcal() {
        assertEquals(35.0, CalorieEstimator.estimateKcal(1_000), 0.0001)
        assertEquals("≈ 35 kcal", CalorieEstimator.estimatedKcalLabel(1_000))
    }

    @Test
    fun factorIsInternalAndNotConfigurable() {
        assertEquals(0.035, CalorieEstimator.KCAL_PER_STEP, 0.000001)
    }
}
