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

/** The validation state of a pending submission. */
enum class PendingSubmissionStatus {
    VALID,
    INVALID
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
    val status: PendingSubmissionStatus,
    val validationError: String?,
    val plan: WorkoutPlanDefinition?
) {
    val workoutDayCount: Int get() = plan?.workoutDays?.size ?: 0
    val restDayCount: Int get() = plan?.restDays?.size ?: 0
    val exerciseCount: Int get() = plan?.exerciseCount ?: 0
    val isApprovable: Boolean get() = status == PendingSubmissionStatus.VALID && plan != null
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
