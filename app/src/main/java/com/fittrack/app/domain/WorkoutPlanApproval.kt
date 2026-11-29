package com.fittrack.app.domain

import java.time.LocalDate

/**
 * The decision of an approval request, taken before anything is written.
 *
 * The decision is pure, so the rules of the approval workflow are the same in the repository, in
 * the view model and in the tests.
 */
sealed interface ApprovalDecision {
    /** The submission may become active on [effectiveStart]. */
    data class Approved(
        val plan: WorkoutPlanDefinition,
        val effectiveStart: LocalDate
    ) : ApprovalDecision

    /** The submission must not become active. [reason] is shown to the user. */
    data class Rejected(val reason: String) : ApprovalDecision
}

/**
 * The rules that decide whether a pending submission may become active.
 *
 * A submission only becomes active after an explicit approval, and only when it passed the
 * validation of the import. An effective date in the past is refused, because it would rewrite
 * the plan of days that already happened. A submission that was already approved or already
 * rejected is never approved or rejected a second time.
 */
object WorkoutPlanApproval {

    fun decide(
        submission: PendingSubmission?,
        effectiveStart: LocalDate,
        today: LocalDate
    ): ApprovalDecision {
        if (submission == null) {
            return ApprovalDecision.Rejected("This submission no longer exists.")
        }
        when (submission.status) {
            SubmissionStatus.PENDING_VALID -> Unit
            SubmissionStatus.PENDING_INVALID -> return ApprovalDecision.Rejected(
                submission.validationError ?: "This submission did not pass validation."
            )

            SubmissionStatus.APPROVED -> return ApprovalDecision.Rejected(
                "This submission was already approved."
            )

            SubmissionStatus.REJECTED -> return ApprovalDecision.Rejected(
                "This submission was already rejected."
            )

            SubmissionStatus.RECEIVED -> return ApprovalDecision.Rejected(
                "This submission is still being checked."
            )
        }
        WorkoutPlanTimeline.rejectionReason(effectiveStart, today)?.let { reason ->
            return ApprovalDecision.Rejected(reason)
        }
        val plan = submission.plan
            ?: return ApprovalDecision.Rejected("This submission has no plan data.")
        return ApprovalDecision.Approved(plan = plan, effectiveStart = effectiveStart)
    }
}
