package com.fittrack.app.domain

/** Where a submission came from. Both routes share the same pipeline. */
enum class WorkoutPlanSource {
    SHARE,
    FILE_PICKER;

    companion object {
        fun fromName(value: String): WorkoutPlanSource =
            entries.firstOrNull { it.name == value } ?: FILE_PICKER
    }
}

/**
 * The state of a received plan document.
 *
 * A document is only ever received, valid pending, invalid, approved or rejected. An invalid
 * document never becomes a plan version and can be dismissed by the user.
 */
enum class SubmissionStatus {
    /** The document was received and waits for its validation. */
    RECEIVED,

    /** The document is a valid plan and waits for the review. */
    PENDING_VALID,

    /** The document could not be read as a plan. It can be dismissed. */
    PENDING_INVALID,

    /** The user approved the document, it became a plan version. */
    APPROVED,

    /** The user rejected the document. */
    REJECTED;

    /** True while the document is still waiting for the user. */
    val isPending: Boolean get() = this == PENDING_VALID || this == PENDING_INVALID

    companion object {
        fun fromName(value: String): SubmissionStatus =
            entries.firstOrNull { it.name == value } ?: PENDING_INVALID
    }
}

/** A plan that was received and waits for the user to review it. */
data class PendingSubmission(
    val submissionId: String,
    val planName: String,
    val description: String?,
    val durationWeeks: Int,
    val source: WorkoutPlanSource,
    val sourceName: String?,
    val submittedAt: Long,
    val status: SubmissionStatus,
    val validationError: String?,
    val plan: WorkoutPlanDefinition?
) {
    val workoutDayCount: Int get() = plan?.workoutDays?.size ?: 0
    val restDayCount: Int get() = plan?.restDays?.size ?: 0
    val exerciseCount: Int get() = plan?.exerciseCount ?: 0
    val isApprovable: Boolean get() = status == SubmissionStatus.PENDING_VALID && plan != null
    val isInvalid: Boolean get() = status == SubmissionStatus.PENDING_INVALID
}

/** The result of handing a document to the submission pipeline. */
sealed interface SubmissionOutcome {
    /** The document was stored as a pending submission. */
    data class Stored(
        val submission: PendingSubmission,
        val duplicate: Boolean = false
    ) : SubmissionOutcome

    /** The document could not be stored at all. */
    data class Failed(val errors: List<String>) : SubmissionOutcome
}

/** The result of approving a pending submission. */
sealed interface ApprovalOutcome {
    data class Approved(val versionId: String) : ApprovalOutcome

    data class Failed(val reason: String) : ApprovalOutcome
}

/** The result of rejecting a pending submission. */
sealed interface RejectionOutcome {
    data object Rejected : RejectionOutcome

    data class Failed(val reason: String) : RejectionOutcome
}

/** The result of removing a submission that cannot be used. */
sealed interface DismissOutcome {
    data object Dismissed : DismissOutcome

    data class Failed(val reason: String) : DismissOutcome
}
