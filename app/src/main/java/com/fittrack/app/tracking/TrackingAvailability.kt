package com.fittrack.app.tracking

import com.fittrack.app.data.StepRepository
import com.fittrack.app.domain.TrackingStatus
import java.time.ZoneId

/**
 * Days that need to be classified once tracking stops.
 *
 * [partiallyTrackedDays] were observed until the service stopped and keep their recorded steps.
 * [unobservedDays] were never observed at all and must not be presented as missed days.
 */
data class TrackingAvailabilityPlan(
    val partiallyTrackedDays: List<Long>,
    val unobservedDays: List<Long>
)

object TrackingAvailability {
    fun plan(
        lastSyncAt: Long?,
        today: Long,
        historyStart: Long? = null,
        zone: ZoneId = ZoneId.systemDefault()
    ): TrackingAvailabilityPlan {
        val firstRelevantDay = historyStart ?: today
        if (lastSyncAt == null) {
            return TrackingAvailabilityPlan(emptyList(), listOf(today))
        }
        val lastContactDay = Attribution.epochDayOf(lastSyncAt, zone)
        if (lastContactDay >= today) {
            return TrackingAvailabilityPlan(listOf(today), emptyList())
        }
        val partiallyTracked = if (lastContactDay >= firstRelevantDay) listOf(lastContactDay) else emptyList()
        val unobserved = (maxOf(lastContactDay + 1, firstRelevantDay)..today).toList()
        return TrackingAvailabilityPlan(partiallyTracked, unobserved)
    }
}

suspend fun markTrackingUnavailable(repository: StepRepository) {
    val today = Attribution.todayEpochDay()
    val state = repository.loadSensorState()
    val plan = TrackingAvailability.plan(
        lastSyncAt = state?.lastSyncAt,
        today = today,
        historyStart = repository.historyStartEpochDay()
    )
    plan.partiallyTrackedDays.forEach { day ->
        repository.setTrackingStatus(day, TrackingStatus.PARTIAL)
    }
    val unobserved = plan.unobservedDays
    if (unobserved.isNotEmpty()) {
        repository.markUnobservedDays(unobserved.first(), unobserved.last())
    }
}
