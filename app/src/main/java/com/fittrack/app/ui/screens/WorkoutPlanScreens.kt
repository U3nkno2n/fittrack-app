package com.fittrack.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseTarget
import com.fittrack.app.domain.PendingSubmission
import com.fittrack.app.domain.PlanExerciseDefinition
import com.fittrack.app.domain.SubmissionStatus
import com.fittrack.app.domain.WorkoutPlanDefinition
import com.fittrack.app.ui.ActivePlanUi
import com.fittrack.app.ui.design.TrailCard
import com.fittrack.app.ui.design.TrailDivider
import com.fittrack.app.ui.design.TrailPill
import com.fittrack.app.ui.design.TrailPrimaryButton
import com.fittrack.app.ui.design.TrailSpace
import com.fittrack.app.ui.design.TrailTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val dateFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy")
private val submittedFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm")

internal fun weekdayLabel(dayOfWeek: Int): String =
    DayOfWeek.of(dayOfWeek).name.lowercase().replaceFirstChar { it.uppercase() }

internal fun targetLabel(target: ExerciseTarget): String = when {
    target.repetitions != null -> "${target.sets ?: 1} × ${target.repetitions}"
    target.durationSeconds != null -> buildString {
        target.sets?.let { append("$it × ") }
        append(durationSecondsLabel(target.durationSeconds))
    }
    else -> "No target"
}

internal fun durationSecondsLabel(seconds: Int): String = when {
    seconds < 60 -> "$seconds s"
    seconds % 60 == 0 -> "${seconds / 60} min"
    else -> "${seconds / 60} min ${seconds % 60} s"
}

@Composable
fun ActivePlanScreen(
    active: ActivePlanUi?,
    definition: WorkoutPlanDefinition?,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onManage: () -> Unit = {},
    onExport: () -> Unit = {}
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TrailSpace.screen)
            .padding(top = TrailSpace.item, bottom = TrailSpace.section)
    ) {
        TrailPill(text = "Back", selected = false, onClick = onBack)
        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = active?.name ?: "Bodyweight programme",
            style = typography.title,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
        )
        active?.description?.let {
            Text(
                text = it,
                style = typography.body,
                color = colors.muted,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        if (!active?.missingWeekdays.isNullOrEmpty()) {
            TrailCard {
                Text(
                    text = "Incomplete plan",
                    style = typography.label,
                    color = colors.warning
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "This plan does not define ${active?.missingWeekdays?.joinToString(", ")}. " +
                        "Those days stay rest days. Import a plan that describes every weekday to " +
                        "change that.",
                    style = typography.caption,
                    color = colors.muted
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
        }

        TrailCard {
            DetailRow("Version", active?.versionNumber?.toString() ?: "1")
            DetailRow("Effective from", active?.effectiveStart?.format(dateFormatter) ?: "Start of history")
            DetailRow(
                "Effective until",
                active?.effectiveEnd?.format(dateFormatter) ?: "Open ended"
            )
            DetailRow("Programme", "${active?.durationWeeks ?: 1} weeks")
            DetailRow(
                "Programme week",
                active?.programmeWeek?.let { "Week $it" } ?: "—"
            )
            DetailRow(
                "Structure",
                "${active?.workoutDayCount ?: 0} workout days · " +
                    "${active?.restDayCount ?: 0} rest days · " +
                    "${active?.exerciseCount ?: 0} exercises"
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        TrailPrimaryButton(
            text = "Manage plan",
            onClick = onManage,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        TrailPill(
            text = "Export JSON",
            selected = false,
            onClick = onExport,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(26.dp))

        Text(
            text = "Programme",
            style = typography.body,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (definition == null) {
            Text(
                text = "The built-in programme is shown in the daily dashboard.",
                style = typography.body,
                color = colors.muted
            )
        } else {
            PlanProgramme(definition = definition)
        }
    }
}

@Composable
internal fun PlanProgramme(
    definition: WorkoutPlanDefinition,
    modifier: Modifier = Modifier
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    val days = definition.days.sortedBy { it.dayOfWeek }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        days.forEach { day ->
            TrailCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = weekdayLabel(day.dayOfWeek),
                        style = typography.title,
                        color = colors.ink
                    )
                    Text(
                        text = if (day.type == DayType.REST) "Rest" else "Workout",
                        style = typography.label,
                        color = colors.muted
                    )
                }
                if (day.name.isNotBlank()) {
                    Text(
                        text = day.name,
                        style = typography.caption,
                        color = colors.muted,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                if (day.exercises.isEmpty()) {
                    Text(
                        text = "No exercises planned.",
                        style = typography.caption,
                        color = colors.muted,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    day.exercises.sortedBy { it.position }.forEachIndexed { index, exercise ->
                        if (index > 0) {
                            TrailDivider(modifier = Modifier.padding(vertical = 8.dp))
                        }
                        ExerciseSummary(exercise = exercise)
                    }
                }
            }
        }
        if (days.none { it.type == DayType.EXERCISE }) {
            Text(
                text = "This plan has no workout day.",
                style = typography.body,
                color = colors.warning
            )
        }
    }
}

@Composable
private fun ExerciseSummary(exercise: PlanExerciseDefinition) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = exercise.name,
                style = typography.body,
                color = colors.ink,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = targetLabel(exercise.target),
                style = typography.label,
                color = colors.muted,
                textAlign = TextAlign.End
            )
        }
        exercise.description?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                style = typography.caption,
                color = colors.muted,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        exercise.restSeconds?.let {
            Text(
                text = "$it s rest",
                style = typography.caption,
                color = colors.muted
            )
        }
        if (exercise.progression.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            exercise.progression.forEach { step ->
                Text(
                    text = "Weeks ${step.fromWeek}–${step.toWeek}: ${targetLabel(step.target)}",
                    style = typography.caption,
                    color = colors.muted
                )
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = typography.label, color = colors.muted)
        Text(text = value, style = typography.label, color = colors.inkSoft)
    }
}

@Composable
fun PendingSubmissionsScreen(
    submissions: List<PendingSubmission>,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onReview: (String) -> Unit = {},
    onDismiss: (String) -> Unit = {},
    onImportJson: () -> Unit = {}
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    val valid = submissions.filter { it.status == SubmissionStatus.PENDING_VALID }
    val invalid = submissions.filter { it.status != SubmissionStatus.PENDING_VALID }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TrailSpace.screen)
            .padding(top = TrailSpace.item, bottom = TrailSpace.section)
    ) {
        TrailPill(text = "Back", selected = false, onClick = onBack)
        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Pending submissions",
            style = typography.title,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = "A plan becomes active only after you approve it and choose a start date.",
            style = typography.caption,
            color = colors.muted,
            modifier = Modifier.padding(top = 2.dp)
        )

        Spacer(modifier = Modifier.height(20.dp))

        if (submissions.isEmpty()) {
            TrailCard {
                Text(
                    text = "No plan is waiting for review.",
                    style = typography.body,
                    color = colors.ink
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Share a plan file to FitTrack or import one with the file picker.",
                    style = typography.caption,
                    color = colors.muted
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                valid.forEach { submission ->
                    PendingSubmissionCard(submission = submission, onReview = onReview)
                }
                invalid.forEach { submission ->
                    InvalidSubmissionCard(submission = submission, onReview = onReview, onDismiss = onDismiss)
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        TrailPrimaryButton(
            text = "Import JSON",
            onClick = onImportJson,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PendingSubmissionCard(
    submission: PendingSubmission,
    onReview: (String) -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography

    TrailCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = submission.planName,
                style = typography.title,
                color = colors.ink,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Valid",
                style = typography.label,
                color = colors.muted
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${submission.durationWeeks} weeks · " +
                "${submission.workoutDayCount} workout days · " +
                "${submission.restDayCount} rest days · " +
                "${submission.exerciseCount} exercises",
            style = typography.caption,
            color = colors.muted
        )
        Text(
            text = "Received ${formatSubmitted(submission.submittedAt)}",
            style = typography.caption,
            color = colors.muted
        )
        Spacer(modifier = Modifier.height(12.dp))
        TrailPill(
            text = "Review",
            selected = false,
            onClick = { onReview(submission.submissionId) }
        )
    }
}

/**
 * A submission that could not be read as a plan.
 *
 * It is never an approvable plan, it shows the reason of the failure and it can be removed, so
 * a broken document does not stay in the list forever.
 */
@Composable
private fun InvalidSubmissionCard(
    submission: PendingSubmission,
    onReview: (String) -> Unit,
    onDismiss: (String) -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography

    TrailCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = submission.planName,
                style = typography.title,
                color = colors.ink,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Invalid",
                style = typography.label,
                color = colors.warning
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "This file did not pass validation, so it can never become a plan.",
            style = typography.caption,
            color = colors.muted
        )
        Text(
            text = "Received ${formatSubmitted(submission.submittedAt)}",
            style = typography.caption,
            color = colors.muted
        )
        if (submission.validationError != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = submission.validationError,
                style = typography.caption,
                color = colors.warning
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TrailPill(
                text = "Details",
                selected = false,
                onClick = { onReview(submission.submissionId) }
            )
            TrailPill(
                text = "Remove",
                selected = false,
                onClick = { onDismiss(submission.submissionId) }
            )
        }
    }
}

@Composable
fun SubmissionReviewScreen(
    submission: PendingSubmission,
    today: LocalDate,
    modifier: Modifier = Modifier,
    selectedEffectiveStart: LocalDate? = null,
    onBack: () -> Unit = {},
    onApprove: (LocalDate) -> Unit = {},
    onReject: () -> Unit = {},
    onDismiss: () -> Unit = {}
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    var effectiveStart by remember(submission.submissionId, selectedEffectiveStart) {
        mutableStateOf(selectedEffectiveStart ?: today)
    }
    val invalid = submission.status != SubmissionStatus.PENDING_VALID

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TrailSpace.screen)
            .padding(top = TrailSpace.item, bottom = TrailSpace.section)
    ) {
        TrailPill(text = "Back", selected = false, onClick = onBack)
        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = submission.planName,
            style = typography.title,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = if (invalid) "Invalid submission" else "Review the proposed programme",
            style = typography.label,
            color = if (invalid) colors.warning else colors.muted,
            modifier = Modifier.padding(top = 2.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))

        if (invalid) {
            TrailCard {
                Text(text = "Validation errors", style = typography.body, color = colors.ink)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = submission.validationError ?: "The file did not pass validation.",
                    style = typography.caption,
                    color = colors.warning
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            TrailPrimaryButton(
                text = "Remove",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
            return@Column
        }

        TrailCard {
            DetailRow("Programme", "${submission.durationWeeks} weeks")
            DetailRow("Workout days", submission.workoutDayCount.toString())
            DetailRow("Rest days", submission.restDayCount.toString())
            DetailRow("Exercises", submission.exerciseCount.toString())
            DetailRow("Received", formatSubmitted(submission.submittedAt))
        }

        Spacer(modifier = Modifier.height(22.dp))

        Text(
            text = "Effective start date",
            style = typography.body,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = "The plan stays inactive until this date. Your current plan keeps running until then.",
            style = typography.caption,
            color = colors.muted,
            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
        )

        EffectiveDateChooser(
            selected = effectiveStart,
            today = today,
            onSelect = { effectiveStart = it }
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Proposed programme",
            style = typography.body,
            color = colors.ink,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(10.dp))

        submission.plan?.let { PlanProgramme(definition = it) }

        Spacer(modifier = Modifier.height(24.dp))

        TrailPrimaryButton(
            text = "Approve from ${effectiveStart.format(dateFormatter)}",
            onClick = { onApprove(effectiveStart) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        TrailPill(
            text = "Reject",
            selected = false,
            onClick = onReject,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun EffectiveDateChooser(
    selected: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit
) {
    val colors = TrailTheme.colors
    val typography = TrailTheme.typography
    val options = listOf(
        "Today" to today,
        "Tomorrow" to today.plusDays(1),
        "Next Monday" to nextMonday(today)
    )

    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (label, date) ->
                TrailPill(
                    text = label,
                    selected = selected == date,
                    onClick = { onSelect(date) }
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        TrailCard {
            Text(
                text = "Selected start date",
                style = typography.label,
                color = colors.muted
            )
            Text(
                text = selected.format(dateFormatter),
                style = typography.body,
                color = colors.ink,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

internal fun nextMonday(today: LocalDate): LocalDate {
    val daysUntilMonday = (8 - today.dayOfWeek.value) % 7
    return today.plusDays(if (daysUntilMonday == 0) 7L else daysUntilMonday.toLong())
}

private fun formatSubmitted(timestamp: Long): String =
    java.time.Instant.ofEpochMilli(timestamp)
        .atZone(java.time.ZoneId.systemDefault())
        .toLocalDateTime()
        .format(submittedFormatter)

@Composable
internal fun DayTypeChooser(
    type: DayType,
    onSelect: (DayType) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TrailPill(
            text = "Workout",
            selected = type == DayType.EXERCISE,
            onClick = { onSelect(DayType.EXERCISE) }
        )
        TrailPill(
            text = "Rest",
            selected = type == DayType.REST,
            onClick = { onSelect(DayType.REST) }
        )
    }
}
