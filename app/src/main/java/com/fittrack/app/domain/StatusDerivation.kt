package com.fittrack.app.domain

import java.time.LocalDate

object StatusDerivation {
    fun statusOf(
        record: DayRecord,
        goal: Int,
        today: LocalDate,
        historyStart: LocalDate?,
        schedule: WeeklySchedule = WeeklySchedule.EMPTY,
        exerciseTrackingStart: LocalDate? = null,
        planResolver: DayPlanResolver = LegacyDayPlanResolver(schedule)
    ): DayStatus {
        if (historyStart == null || record.date.isBefore(historyStart)) return DayStatus.OUTSIDE_HISTORY
        if (record.date.isAfter(today)) return DayStatus.FUTURE
        if (goal <= 0) return DayStatus.PENDING
        val policy = DayCompletionPolicy(goal, schedule, exerciseTrackingStart, planResolver)
        if (policy.isDayComplete(record)) return DayStatus.COMPLETED
        if (record.date == today) return DayStatus.PENDING
        if (record.steps < goal && record.trackingStatus != TrackingStatus.OK) {
            return DayStatus.TRACKING_GAP
        }
        return DayStatus.MISSED
    }
}
