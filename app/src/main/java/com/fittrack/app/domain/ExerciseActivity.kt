package com.fittrack.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** The visual state of one day in the exercise activity chart. */
enum class ActivityLevel {
    /** A workout was prescribed and nothing was completed. */
    NONE,

    /** Some of the prescribed exercises were completed. */
    LOW,

    /** Most of the prescribed exercises were completed. */
    MEDIUM,

    /** Every prescribed exercise was completed. */
    HIGH,

    /** A rest day. It never counts as a missed workout. */
    REST,

    /** The day was never tracked under the workout rules, so nothing can be said about it. */
    UNKNOWN
}

/** One day of the exercise activity chart. */
data class ActivityDay(
    val date: LocalDate,
    val level: ActivityLevel,
    val prescribed: Int,
    val completed: Int,
    val dayType: DayType,
    val focus: String
)

/** The summary of the exercise activity over the shown period. */
data class ExerciseActivitySummary(
    val days: List<ActivityDay>,
    val start: LocalDate,
    val end: LocalDate,
    val workoutsCompleted: Int = 0,
    val activeTrainingDays: Int = 0,
    val prescribedExercises: Int = 0,
    val completedExercises: Int = 0,
    val workoutsLast30Days: Int = 0
) {
    val completionRate: Int
        get() = if (prescribedExercises <= 0) {
            0
        } else {
            (completedExercises * 100) / prescribedExercises
        }

    val hasData: Boolean
        get() = days.any { it.level != ActivityLevel.UNKNOWN && it.level != ActivityLevel.REST }
}

/**
 * Builds the exercise activity chart.
 *
 * The chart counts completed exercises against the exercises that were prescribed on that exact
 * date, so it follows the plan version that was effective then and never changes when the active
 * plan changes.
 */
object ExerciseActivityCalculator {
    const val DEFAULT_WEEKS = 26

    fun calculate(
        today: LocalDate,
        resolver: DayPlanResolver,
        completionByDate: Map<LocalDate, ExerciseCompletion>,
        recordsByDate: Map<LocalDate, DayRecord>,
        historyStart: LocalDate?,
        exerciseTrackingStart: LocalDate?,
        weeks: Int = DEFAULT_WEEKS
    ): ExerciseActivitySummary {
        val start = today.minusWeeks((weeks - 1).toLong())
        val days = (0 until weeks * 7).map { offset ->
            val date = start.plusDays(offset.toLong())
            activityOf(
                date = date,
                today = today,
                resolver = resolver,
                completion = completionByDate[date] ?: ExerciseCompletion.EMPTY,
                record = recordsByDate[date],
                historyStart = historyStart,
                exerciseTrackingStart = exerciseTrackingStart
            )
        }
        val known = days.filter { it.level != ActivityLevel.UNKNOWN && it.level != ActivityLevel.REST }
        val last30 = today.minusDays(29)
        return ExerciseActivitySummary(
            days = days,
            start = start,
            end = today,
            workoutsCompleted = days.count { it.level == ActivityLevel.HIGH },
            activeTrainingDays = days.count { it.completed > 0 },
            prescribedExercises = known.sumOf { it.prescribed },
            completedExercises = known.sumOf { it.completed },
            workoutsLast30Days = days.count { it.level == ActivityLevel.HIGH && !it.date.isBefore(last30) }
        )
    }

    fun activityOf(
        date: LocalDate,
        today: LocalDate,
        resolver: DayPlanResolver,
        completion: ExerciseCompletion,
        record: DayRecord?,
        historyStart: LocalDate?,
        exerciseTrackingStart: LocalDate?
    ): ActivityDay {
        val plan = resolver.resolve(date, record?.dayTypeOverride)
        val prescribed = plan.exercises.size
        val completed = plan.exercises.count { completion.states[it.id] == true }
        if (historyStart != null && date.isBefore(historyStart)) {
            return ActivityDay(date, ActivityLevel.UNKNOWN, prescribed, completed, plan.dayType, plan.focus)
        }
        if (date.isAfter(today)) {
            return ActivityDay(date, ActivityLevel.UNKNOWN, prescribed, completed, plan.dayType, plan.focus)
        }
        if (plan.dayType == DayType.REST || prescribed == 0) {
            return ActivityDay(date, ActivityLevel.REST, prescribed, completed, plan.dayType, plan.focus)
        }
        val neverTracked = exerciseTrackingStart == null ||
            date.isBefore(exerciseTrackingStart)
        if (neverTracked && completion.isEmpty) {
            return ActivityDay(date, ActivityLevel.UNKNOWN, prescribed, completed, plan.dayType, plan.focus)
        }
        if (record == null && completion.isEmpty) {
            return ActivityDay(date, ActivityLevel.UNKNOWN, prescribed, completed, plan.dayType, plan.focus)
        }
        val level = when {
            completed <= 0 -> ActivityLevel.NONE
            completed >= prescribed -> ActivityLevel.HIGH
            completed * 2 >= prescribed -> ActivityLevel.MEDIUM
            else -> ActivityLevel.LOW
        }
        return ActivityDay(date, level, prescribed, completed, plan.dayType, plan.focus)
    }

    /**
     * The weeks of the chart, one column per calendar week.
     *
     * The first column is padded with nulls so that every column starts on a Monday and the
     * weekday labels of the chart line up with the days.
     */
    fun weekColumns(days: List<ActivityDay>): List<List<ActivityDay?>> {
        if (days.isEmpty()) return emptyList()
        val first = days.first().date
        val leading = (first.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
        val padded = List<ActivityDay?>(leading) { null } + days
        return padded.chunked(7)
    }

    fun rangeLabel(start: LocalDate, end: LocalDate): String {
        val formatter = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy")
        return "${start.format(formatter)} – ${end.format(formatter)}"
    }

    fun weekCount(start: LocalDate, end: LocalDate): Long =
        ChronoUnit.WEEKS.between(start, end) + 1

    fun firstDayOfWeek(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}
