package com.fittrack.app.data

import com.fittrack.app.domain.DayRecord
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseCompletion
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.tracking.SensorSnapshot
import java.time.LocalDate

fun SensorStateEntity.toSnapshot(): SensorSnapshot = SensorSnapshot(
    epochId = epochId,
    lastRawCounter = lastRawCounter,
    lastEventMonoNs = lastEventMonoNs,
    lastEventWallMs = lastEventWallMs,
    anchorMonoNs = anchorMonoNs,
    anchorWallMs = anchorWallMs,
    zoneId = zoneId,
    lastSyncAt = lastSyncAt
)

fun SensorSnapshot.toEntity(): SensorStateEntity = SensorStateEntity(
    id = 1,
    epochId = epochId,
    lastRawCounter = lastRawCounter,
    lastEventMonoNs = lastEventMonoNs,
    lastEventWallMs = lastEventWallMs,
    anchorMonoNs = anchorMonoNs,
    anchorWallMs = anchorWallMs,
    zoneId = zoneId,
    lastSyncAt = lastSyncAt
)

fun DailyActivityEntity.toDayRecord(
    exerciseCompletion: ExerciseCompletion = ExerciseCompletion.EMPTY
): DayRecord = DayRecord(
    date = LocalDate.ofEpochDay(dateEpochDay),
    steps = steps,
    trackingStatus = TrackingStatus.valueOf(trackingStatus),
    dayTypeOverride = dayTypeOverride?.let { DayType.valueOf(it) },
    exerciseCompletion = exerciseCompletion
)

fun List<ExerciseCompletionEntity>.toExerciseCompletion(): ExerciseCompletion =
    ExerciseCompletion(associate { it.exerciseId to it.completed })
