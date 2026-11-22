package com.fittrack.app.domain

import java.time.LocalDate

object StatusDerivation {
    fun statusOf(
        record: DayRecord,
        goal: Int,
        today: LocalDate,
        historyStart: LocalDate?
    ): DayStatus {
        if (historyStart == null || record.date.isBefore(historyStart)) return DayStatus.OUTSIDE_HISTORY
        if (record.date.isAfter(today)) return DayStatus.FUTURE
        if (record.steps >= goal) return DayStatus.COMPLETED
        if (record.date == today) return DayStatus.PENDING
        return when (record.trackingStatus) {
            TrackingStatus.OK -> DayStatus.MISSED
            TrackingStatus.PARTIAL, TrackingStatus.NO_DATA -> DayStatus.TRACKING_GAP
        }
    }
}
