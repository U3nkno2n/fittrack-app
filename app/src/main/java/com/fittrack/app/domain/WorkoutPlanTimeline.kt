package com.fittrack.app.domain

import java.time.LocalDate

/**
 * The change that one plan version causes on the versions that came before it.
 *
 * A version that is closed keeps its history: it still covers every day up to its last day. A
 * version that is superseded starts in the future and is dropped, because the new version takes
 * over before it ever started.
 */
data class VersionClosure(
    val versionId: String,
    val effectiveEnd: LocalDate?,
    val superseded: Boolean
)

/**
 * The rules of the plan timeline.
 *
 * The timeline is a set of half open windows: a version covers the day it starts and every day
 * up to and including the day it ends. Two versions can therefore never cover the same day, and
 * the timeline can never have a gap.
 */
object WorkoutPlanTimeline {

    /** The last day that the old plan still covers when the new plan starts on [effectiveStart]. */
    fun lastDayOfTheOldPlan(effectiveStart: LocalDate): LocalDate = effectiveStart.minusDays(1)

    /**
     * The changes that a new version starting on [effectiveStart] causes.
     *
     * The new version itself is never part of the result, so it can never close or supersede
     * itself. Versions that already end earlier keep their end, so the history of a plan that
     * was replaced twice is never rewritten.
     */
    fun closures(
        versions: List<PlanVersion>,
        effectiveStart: LocalDate,
        newVersionId: String
    ): List<VersionClosure> {
        return versions.asSequence()
            .filter { it.versionId != newVersionId }
            .mapNotNull { version ->
                if (!version.effectiveStart.isBefore(effectiveStart)) {
                    VersionClosure(
                        versionId = version.versionId,
                        effectiveEnd = version.effectiveEnd,
                        superseded = true
                    )
                } else {
                    val existingEnd = version.effectiveEnd
                    val newEnd = if (existingEnd == null) {
                        lastDayOfTheOldPlan(effectiveStart)
                    } else {
                        minOf(existingEnd, lastDayOfTheOldPlan(effectiveStart))
                    }
                    if (existingEnd == newEnd) {
                        null
                    } else {
                        VersionClosure(
                            versionId = version.versionId,
                            effectiveEnd = newEnd,
                            superseded = false
                        )
                    }
                }
            }
            .toList()
    }

    /**
     * Checks that the versions cover every day at most once.
     *
     * The check is used by the tests and by the approval, so an overlap can never reach the
     * database.
     */
    fun hasNoOverlap(versions: List<PlanVersion>): Boolean {
        var coveredUntil: LocalDate? = null
        versions.sortedBy { it.effectiveStart }.forEach { version ->
            val covered = coveredUntil
            if (covered != null && !version.effectiveStart.isAfter(covered)) return false
            coveredUntil = version.effectiveEnd ?: LocalDate.MAX
        }
        return true
    }

    /** The reason why a plan cannot start on [effectiveStart], or null when it can. */
    fun rejectionReason(effectiveStart: LocalDate, today: LocalDate): String? =
        if (effectiveStart.isBefore(today)) {
            "The effective date must not be in the past. Choose today or a later date."
        } else {
            null
        }
}
