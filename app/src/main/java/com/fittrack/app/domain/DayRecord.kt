package com.fittrack.app.domain

import java.time.LocalDate

data class DayRecord(
    val date: LocalDate,
    val steps: Int,
    val trackingStatus: TrackingStatus,
    val dayTypeOverride: DayType? = null,
    val exerciseCompletion: ExerciseCompletion = ExerciseCompletion.EMPTY,
    val hasActivityRecord: Boolean = true
)
