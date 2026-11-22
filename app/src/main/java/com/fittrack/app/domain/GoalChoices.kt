package com.fittrack.app.domain

object GoalChoices {
    val INITIAL_CHOICES: List<Int> = listOf(4_000, 6_000, 8_000, 10_000)

    fun isValid(goal: Int): Boolean = goal in INITIAL_CHOICES
}
