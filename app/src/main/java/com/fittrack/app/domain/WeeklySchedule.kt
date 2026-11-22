package com.fittrack.app.domain

import java.time.DayOfWeek
import java.time.LocalDate

data class WeeklySchedule(val byDayOfWeek: Map<Int, DayType>) {
    val isComplete: Boolean
        get() = DayOfWeek.entries.all { byDayOfWeek.containsKey(it.value) }

    fun typeFor(dayOfWeek: Int): DayType = byDayOfWeek[dayOfWeek] ?: DayType.EXERCISE

    fun effectiveType(date: LocalDate, override: DayType? = null): DayType =
        override ?: typeFor(date.dayOfWeek.value)

    fun withType(dayOfWeek: Int, dayType: DayType): WeeklySchedule =
        copy(byDayOfWeek = byDayOfWeek + (dayOfWeek to dayType))

    companion object {
        val EMPTY: WeeklySchedule = WeeklySchedule(emptyMap())

        fun fromMap(types: Map<Int, DayType>): WeeklySchedule = WeeklySchedule(types)
    }
}
