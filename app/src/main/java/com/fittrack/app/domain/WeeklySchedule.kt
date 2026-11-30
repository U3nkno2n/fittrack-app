package com.fittrack.app.domain

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * The legacy weekly schedule of the built-in programme.
 *
 * It describes the character of every weekday for the dates that no imported workout plan
 * covers. It has no weekday of its own: a day that the schedule does not mention is a workout
 * day, exactly like every other day, and no weekday is ever turned into a rest day by a rule
 * that lives outside the plan data.
 *
 * The active workout plan is the only authority for a date that a plan version covers. This
 * schedule is only the fallback of the dates before the first approval.
 */
data class WeeklySchedule(val byDayOfWeek: Map<Int, DayType>) {
    val isComplete: Boolean
        get() = DayOfWeek.entries.all { byDayOfWeek.containsKey(it.value) }

    fun typeFor(dayOfWeek: Int): DayType =
        byDayOfWeek[dayOfWeek] ?: DayType.EXERCISE

    fun effectiveType(date: LocalDate, override: DayType? = null): DayType =
        override ?: typeFor(date.dayOfWeek.value)

    fun withType(dayOfWeek: Int, dayType: DayType): WeeklySchedule =
        copy(byDayOfWeek = byDayOfWeek + (dayOfWeek to dayType))

    companion object {
        val EMPTY: WeeklySchedule = WeeklySchedule(emptyMap())

        fun fromMap(types: Map<Int, DayType>): WeeklySchedule = WeeklySchedule(types)
    }
}
