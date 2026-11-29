package com.fittrack.app.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutPlanTimelineTest {
    private val today = LocalDate.of(2026, 11, 25)

    private fun version(
        versionId: String,
        planId: String = "plan-1",
        versionNumber: Int = 1,
        effectiveStart: LocalDate = today,
        effectiveEnd: LocalDate? = null
    ) = PlanVersion(
        versionId = versionId,
        planId = planId,
        versionNumber = versionNumber,
        name = "Programme",
        description = null,
        durationWeeks = 8,
        effectiveStart = effectiveStart,
        effectiveEnd = effectiveEnd,
        source = "IMPORT",
        createdAt = 0L
    )

    @Test
    fun theOldPlanIsClosedTheDayBeforeTheNewPlanStarts() {
        val closures = WorkoutPlanTimeline.closures(
            versions = listOf(version("v1", effectiveStart = LocalDate.of(2026, 11, 1))),
            effectiveStart = today,
            newVersionId = "v2"
        )

        assertEquals(1, closures.size)
        assertEquals("v1", closures.first().versionId)
        assertEquals(LocalDate.of(2026, 11, 24), closures.first().effectiveEnd)
        assertFalse(closures.first().superseded)
    }

    @Test
    fun theNewVersionNeverClosesOrSupersedesItself() {
        val newVersion = version("v2", versionNumber = 2, effectiveStart = today)

        val closures = WorkoutPlanTimeline.closures(
            versions = listOf(version("v1", effectiveStart = LocalDate.of(2026, 11, 1)), newVersion),
            effectiveStart = today,
            newVersionId = "v2"
        )

        assertTrue(closures.none { it.versionId == "v2" })
    }

    @Test
    fun aVersionThatStartsLaterIsSuperseded() {
        val closures = WorkoutPlanTimeline.closures(
            versions = listOf(
                version("v1", effectiveStart = LocalDate.of(2026, 11, 1)),
                version("v3", versionNumber = 3, effectiveStart = LocalDate.of(2026, 12, 1))
            ),
            effectiveStart = today,
            newVersionId = "v2"
        )

        val superseded = closures.single { it.versionId == "v3" }
        assertTrue(superseded.superseded)
    }

    @Test
    fun aVersionThatStartsOnTheSameDayIsSuperseded() {
        val closures = WorkoutPlanTimeline.closures(
            versions = listOf(version("v1", effectiveStart = today)),
            effectiveStart = today,
            newVersionId = "v2"
        )

        assertTrue(closures.single().superseded)
    }

    @Test
    fun aVersionThatAlreadyEndsEarlierKeepsItsEnd() {
        val closures = WorkoutPlanTimeline.closures(
            versions = listOf(
                version("v1", effectiveStart = LocalDate.of(2026, 11, 1), effectiveEnd = LocalDate.of(2026, 11, 10))
            ),
            effectiveStart = today,
            newVersionId = "v2"
        )

        assertTrue(closures.isEmpty())
    }

    @Test
    fun aVersionThatAlreadyEndsOnTheLastDayIsNotChanged() {
        val closures = WorkoutPlanTimeline.closures(
            versions = listOf(
                version("v1", effectiveStart = LocalDate.of(2026, 11, 1), effectiveEnd = LocalDate.of(2026, 11, 24))
            ),
            effectiveStart = today,
            newVersionId = "v2"
        )

        assertTrue(closures.isEmpty())
    }

    @Test
    fun theTimelineHasNoOverlapAfterTheClosure() {
        val old = version("v1", effectiveStart = LocalDate.of(2026, 11, 1))
        val new = version("v2", versionNumber = 2, effectiveStart = today)

        val closures = WorkoutPlanTimeline.closures(
            versions = listOf(old, new),
            effectiveStart = today,
            newVersionId = "v2"
        )
        val closedOld = old.copy(effectiveEnd = closures.single().effectiveEnd)

        assertTrue(WorkoutPlanTimeline.hasNoOverlap(listOf(closedOld, new)))
    }

    @Test
    fun anOverlapIsDetected() {
        val first = version("v1", effectiveStart = LocalDate.of(2026, 11, 1))
        val second = version("v2", versionNumber = 2, effectiveStart = LocalDate.of(2026, 11, 10))

        assertFalse(WorkoutPlanTimeline.hasNoOverlap(listOf(first, second)))
    }

    @Test
    fun versionsThatFollowEachOtherDoNotOverlap() {
        val first = version(
            "v1",
            effectiveStart = LocalDate.of(2026, 11, 1),
            effectiveEnd = LocalDate.of(2026, 11, 24)
        )
        val second = version("v2", versionNumber = 2, effectiveStart = today)

        assertTrue(WorkoutPlanTimeline.hasNoOverlap(listOf(first, second)))
    }

    @Test
    fun aFutureEffectiveDateIsAccepted() {
        assertNull(WorkoutPlanTimeline.rejectionReason(today, today))
        assertNull(WorkoutPlanTimeline.rejectionReason(today.plusDays(30), today))
    }

    @Test
    fun anEffectiveDateInThePastIsRejected() {
        val reason = WorkoutPlanTimeline.rejectionReason(today.minusDays(1), today)

        assertEquals(
            "The effective date must not be in the past. Choose today or a later date.",
            reason
        )
    }

    @Test
    fun theLastDayOfTheOldPlanIsTheDayBeforeTheNewPlan() {
        assertEquals(
            LocalDate.of(2026, 11, 24),
            WorkoutPlanTimeline.lastDayOfTheOldPlan(LocalDate.of(2026, 11, 25))
        )
    }
}
