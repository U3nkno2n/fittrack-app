package com.fittrack.app.domain

import kotlin.math.round

object CalorieEstimator {
    const val KCAL_PER_STEP = 0.035

    fun estimateKcal(steps: Int): Double = steps * KCAL_PER_STEP

    fun estimatedKcal(steps: Int): Int = round(estimateKcal(steps)).toInt()

    fun estimatedKcalLabel(steps: Int): String = "≈ ${estimatedKcal(steps)} kcal"
}
