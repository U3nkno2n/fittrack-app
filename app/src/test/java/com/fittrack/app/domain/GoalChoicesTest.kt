package com.fittrack.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalChoicesTest {
    @Test
    fun exactlyFourInitialChoicesAreOffered() {
        assertEquals(listOf(4_000, 6_000, 8_000, 10_000), GoalChoices.INITIAL_CHOICES)
        assertEquals(4, GoalChoices.INITIAL_CHOICES.size)
    }

    @Test
    fun allOfferedGoalsAreValid() {
        GoalChoices.INITIAL_CHOICES.forEach { goal ->
            assertTrue("expected $goal to be valid", GoalChoices.isValid(goal))
        }
    }

    @Test
    fun goalsOutsideTheOfferedChoicesAreRejected() {
        assertFalse(GoalChoices.isValid(3_999))
        assertFalse(GoalChoices.isValid(0))
        assertFalse(GoalChoices.isValid(12_000))
    }
}
