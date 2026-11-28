package com.fittrack.app.domain

import java.time.DayOfWeek

data class ScheduleSelection(val selections: Map<Int, DayType> = emptyMap()) {
    val selectedDays: Int
        get() = DayOfWeek.entries.count { selections.containsKey(it.value) }

    val allDaysSelected: Boolean
        get() = DayOfWeek.entries.all { selections.containsKey(it.value) }

    fun select(dayOfWeek: Int, dayType: DayType): ScheduleSelection =
        copy(selections = selections + (dayOfWeek to WeeklySchedule.normalizedType(dayOfWeek, dayType)))

    fun toSchedule(): WeeklySchedule = WeeklySchedule(selections)
}
