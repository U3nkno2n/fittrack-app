package com.fittrack.app.tracking

import com.fittrack.app.domain.TrackingStatus
import java.time.ZoneId

object TrackingContinuity {
    const val MIN_INTERRUPTION_MS = 60_000L

    fun interruptedDays(
        lastContactWallMs: Long?,
        nowWallMs: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<Long> {
        if (lastContactWallMs == null) return emptyList()
        if (nowWallMs - lastContactWallMs < MIN_INTERRUPTION_MS) return emptyList()
        val firstDay = Attribution.epochDayOf(lastContactWallMs, zone)
        val lastDay = Attribution.epochDayOf(nowWallMs, zone)
        return (firstDay..lastDay).toList()
    }

    fun statusFor(day: Long, firstDay: Long, lastDay: Long): TrackingStatus = when (day) {
        firstDay, lastDay -> TrackingStatus.PARTIAL
        else -> TrackingStatus.NO_DATA
    }
}
