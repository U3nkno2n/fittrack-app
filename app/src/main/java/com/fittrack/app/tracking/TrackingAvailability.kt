package com.fittrack.app.tracking

import com.fittrack.app.data.StepRepository
import com.fittrack.app.domain.TrackingStatus

suspend fun markTrackingUnavailable(repository: StepRepository) {
    val today = Attribution.todayEpochDay()
    val state = repository.loadSensorState()
    val lastTrackedDay = state?.let { Attribution.epochDayOf(it.lastEventWallMs) }
    if (lastTrackedDay != null && lastTrackedDay < today) {
        repository.setTrackingStatus(lastTrackedDay, TrackingStatus.PARTIAL)
    }
    val status = if (lastTrackedDay == today) {
        TrackingStatus.PARTIAL
    } else {
        TrackingStatus.NO_DATA
    }
    repository.setTrackingStatus(today, status)
}
