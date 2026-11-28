package com.fittrack.app.domain

import java.time.DayOfWeek
import java.time.LocalDate

data class WeeklySchedule(val byDayOfWeek: Map<Int, DayType>) {
    val isComplete: Boolean
        get() = DayOfWeek.entries.all { byDayOfWeek.containsKey(it.value) }

    fun typeFor(dayOfWeek: Int): DayType =
        if (dayOfWeek == DayOfWeek.SUNDAY.value) {
            DayType.REST
        } else {
            byDayOfWeek[dayOfWeek] ?: DayType.EXERCISE
        }

    fun effectiveType(date: LocalDate, override: DayType? = null): DayType =
        override ?: typeFor(date.dayOfWeek.value)

    fun withType(dayOfWeek: Int, dayType: DayType): WeeklySchedule =
        copy(byDayOfWeek = byDayOfWeek + (dayOfWeek to normalizedType(dayOfWeek, dayType)))

    companion object {
        val EMPTY: WeeklySchedule = WeeklySchedule(emptyMap())

        fun fromMap(types: Map<Int, DayType>): WeeklySchedule = WeeklySchedule(types)

        /**
         * Sunday is a full rest day in the approved schedule and never carries exercises, so an
         * exercise choice for Sunday is stored as a rest day instead of being a no-op.
         */
        fun normalizedType(dayOfWeek: Int, dayType: DayType): DayType =
            if (dayOfWeek == DayOfWeek.SUNDAY.value) DayType.REST else dayType
    }
}
