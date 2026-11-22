package com.fittrack.app.domain

import java.time.LocalDate

object StreakCalculator {
    fun currentStreak(
        records: List<DayRecord>,
        goal: Int,
        today: LocalDate,
        historyStart: LocalDate?
    ): Int {
        if (goal <= 0) return 0
        val byDate = records.associateBy { it.date }
        var cursor = if (isCompleted(byDate, today, goal)) today else today.minusDays(1)
        var streak = 0
        while (true) {
            if (historyStart != null && cursor.isBefore(historyStart)) break
            if (!isCompleted(byDate, cursor, goal)) break
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun longestStreak(
        records: List<DayRecord>,
        goal: Int,
        historyStart: LocalDate?
    ): Int {
        if (goal <= 0) return 0
        var best = 0
        var run = 0
        var previous: LocalDate? = null
        records.sortedBy { it.date }.forEach { record ->
            if (historyStart != null && record.date.isBefore(historyStart)) return@forEach
            if (record.steps >= goal) {
                run = if (previous != null && previous.plusDays(1) == record.date) run + 1 else 1
                if (run > best) best = run
            } else {
                run = 0
            }
            previous = record.date
        }
        return best
    }

    fun mergeHighWater(stored: Int, computed: Int): Int = maxOf(stored, computed)

    private fun isCompleted(byDate: Map<LocalDate, DayRecord>, date: LocalDate, goal: Int): Boolean =
        byDate[date]?.steps?.let { it >= goal } == true
}
