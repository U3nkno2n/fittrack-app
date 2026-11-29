package com.fittrack.app.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rules of the approval workflow.
 *
 * A submission only becomes active after an explicit approval, and only when it passed the
 * validation of the import.
 */
class WorkoutPlanApprovalTest {

    private val today = LocalDate.of(2026, 11, 28)

    @Test
    fun aValidSubmissionIsApprovedForToday() {
        val decision = WorkoutPlanApproval.decide(
            submission = validSubmission(),
            effectiveStart = today,
            today = today
        )

        assertTrue(decision is ApprovalDecision.Approved)
        decision as ApprovalDecision.Approved
        assertEquals(today, decision.effectiveStart)
        assertEquals("Test plan", decision.plan.name)
    }

    @Test
    fun aValidSubmissionIsApprovedForALaterDate() {
        val decision = WorkoutPlanApproval.decide(
            submission = validSubmission(),
            effectiveStart = today.plusDays(3),
            today = today
        )

        assertTrue(decision is ApprovalDecision.Approved)
        assertEquals(today.plusDays(3), (decision as ApprovalDecision.Approved).effectiveStart)
    }

    @Test
    fun anEffectiveDateInThePastIsRejected() {
        val decision = WorkoutPlanApproval.decide(
            submission = validSubmission(),
            effectiveStart = today.minusDays(1),
            today = today
        )

        assertTrue(decision is ApprovalDecision.Rejected)
        assertTrue((decision as ApprovalDecision.Rejected).reason.contains("must not be in the past"))
    }

    @Test
    fun anInvalidSubmissionIsRejectedWithItsValidationErrors() {
        val decision = WorkoutPlanApproval.decide(
            submission = invalidSubmission(),
            effectiveStart = today,
            today = today
        )

        assertTrue(decision is ApprovalDecision.Rejected)
        assertEquals("plan.days: a plan object is required.", (decision as ApprovalDecision.Rejected).reason)
    }

    @Test
    fun anInvalidSubmissionWithoutAMessageIsRejected() {
        val decision = WorkoutPlanApproval.decide(
            submission = invalidSubmission(validationError = null),
            effectiveStart = today,
            today = today
        )

        assertTrue(decision is ApprovalDecision.Rejected)
        assertEquals(
            "This submission did not pass validation.",
            (decision as ApprovalDecision.Rejected).reason
        )
    }

    @Test
    fun aSubmissionWithoutPlanDataIsRejected() {
        val decision = WorkoutPlanApproval.decide(
            submission = validSubmission(plan = null),
            effectiveStart = today,
            today = today
        )

        assertTrue(decision is ApprovalDecision.Rejected)
        assertEquals("This submission has no plan data.", (decision as ApprovalDecision.Rejected).reason)
    }

    @Test
    fun aMissingSubmissionIsRejected() {
        val decision = WorkoutPlanApproval.decide(
            submission = null,
            effectiveStart = today,
            today = today
        )

        assertTrue(decision is ApprovalDecision.Rejected)
        assertEquals("This submission no longer exists.", (decision as ApprovalDecision.Rejected).reason)
    }

    private fun validSubmission(plan: WorkoutPlanDefinition? = samplePlan()): PendingSubmission =
        PendingSubmission(
            submissionId = "submission-1",
            planName = "Test plan",
            description = null,
            durationWeeks = 4,
            source = WorkoutPlanSource.FILE_PICKER,
            sourceName = "plan.json",
            submittedAt = 0L,
            status = SubmissionStatus.PENDING_VALID,
            validationError = null,
            plan = plan
        )

    private fun invalidSubmission(validationError: String? = "plan.days: a plan object is required.") =
        PendingSubmission(
            submissionId = "submission-2",
            planName = "Unreadable plan",
            description = null,
            durationWeeks = 0,
            source = WorkoutPlanSource.SHARE,
            sourceName = null,
            submittedAt = 0L,
            status = SubmissionStatus.PENDING_INVALID,
            validationError = validationError,
            plan = null
        )

    private fun samplePlan(): WorkoutPlanDefinition = WorkoutPlanDefinition(
        name = "Test plan",
        description = null,
        durationWeeks = 4,
        days = listOf(
            PlanDayDefinition(
                dayOfWeek = 1,
                name = "Push",
                type = DayType.EXERCISE,
                exercises = listOf(
                    PlanExerciseDefinition(
                        id = "push-ups",
                        name = "Push-ups",
                        target = ExerciseTarget(sets = 3, repetitions = 12),
                        position = 0
                    )
                )
            ),
            PlanDayDefinition(
                dayOfWeek = 7,
                name = "Rest",
                type = DayType.REST,
                exercises = emptyList()
            )
        )
    )
}
