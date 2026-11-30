package com.fittrack.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.fittrack.app.domain.ActivityDay
import com.fittrack.app.domain.ActivityLevel
import com.fittrack.app.domain.DayRecord
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseActivitySummary
import com.fittrack.app.domain.ExerciseCompletion
import com.fittrack.app.domain.ExerciseTarget
import com.fittrack.app.domain.FitTrackStateBuilder
import com.fittrack.app.domain.PendingSubmission
import com.fittrack.app.domain.SubmissionStatus
import com.fittrack.app.domain.PlanDayDefinition
import com.fittrack.app.domain.PlanExerciseDefinition
import com.fittrack.app.domain.ProgressionStep
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.domain.WorkoutPlanDefinition
import com.fittrack.app.domain.WorkoutPlanSource
import com.fittrack.app.ui.ActivePlanUi
import com.fittrack.app.ui.FitTrackUiState
import com.fittrack.app.ui.PlanOverview
import com.fittrack.app.ui.WeekPlan
import com.fittrack.app.ui.design.TrailSpace
import com.fittrack.app.ui.design.TrailTheme
import java.time.LocalDate

private val previewToday = LocalDate.of(2026, 11, 25)
private val previewGoal = 10_000

private val previewSchedule = WeeklySchedule.EMPTY
    .withType(1, DayType.EXERCISE)
    .withType(2, DayType.REST)
    .withType(3, DayType.REST)
    .withType(4, DayType.REST)
    .withType(5, DayType.REST)
    .withType(6, DayType.REST)
    .withType(7, DayType.REST)

private val previewRecords = listOf(
    DayRecord(previewToday, 6_543, TrackingStatus.OK),
    DayRecord(
        date = LocalDate.of(2026, 11, 23),
        steps = 11_204,
        trackingStatus = TrackingStatus.OK,
        exerciseCompletion = ExerciseCompletion(
            states = mapOf(
                "Push-ups" to true,
                "Squats" to true,
                "Plank" to false
            )
        )
    ),
    DayRecord(
        date = LocalDate.of(2026, 11, 24),
        steps = 3_210,
        trackingStatus = TrackingStatus.PARTIAL
    )
)

private val previewDefinition = WorkoutPlanDefinition(
    name = "Progressive Bodyweight Programme",
    description = "Eight weeks of push, pull and legs work.",
    durationWeeks = 8,
    days = listOf(
        PlanDayDefinition(
            dayOfWeek = 1,
            name = "Push and Core",
            type = DayType.EXERCISE,
            exercises = listOf(
                PlanExerciseDefinition(
                    id = "push-ups",
                    name = "Push-ups",
                    description = "Keep the elbows close to the body.",
                    restSeconds = 60,
                    target = ExerciseTarget(sets = 3, repetitions = 12),
                    position = 0,
                    progression = listOf(
                        ProgressionStep(1, 2, ExerciseTarget(sets = 3, repetitions = 10)),
                        ProgressionStep(3, 8, ExerciseTarget(sets = 4, repetitions = 12))
                    )
                ),
                PlanExerciseDefinition(
                    id = "plank",
                    name = "Plank",
                    target = ExerciseTarget(sets = 3, durationSeconds = 40),
                    position = 1
                )
            )
        ),
        PlanDayDefinition(
            dayOfWeek = 2,
            name = "Pull and Core",
            type = DayType.EXERCISE,
            exercises = listOf(
                PlanExerciseDefinition(
                    id = "superman-pulls",
                    name = "Superman pulls",
                    target = ExerciseTarget(sets = 3, repetitions = 12),
                    position = 0
                )
            )
        ),
        PlanDayDefinition(
            dayOfWeek = 3,
            name = "Legs",
            type = DayType.EXERCISE,
            exercises = listOf(
                PlanExerciseDefinition(
                    id = "squats",
                    name = "Bodyweight squats",
                    target = ExerciseTarget(sets = 3, repetitions = 15),
                    position = 0
                )
            )
        )
    ) + (4..7).map { day ->
        PlanDayDefinition(
            dayOfWeek = day,
            name = if (day == 7) "Full Rest" else "Mobility",
            type = DayType.REST,
            exercises = emptyList()
        )
    }
)

/** A short plan, so that the whole review fits on a small screen. */
private val previewCompactDefinition = WorkoutPlanDefinition(
    name = "Upper Body Strength",
    description = "A four week push and pull block.",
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
        )
    ) + (2..7).map { day ->
        PlanDayDefinition(
            dayOfWeek = day,
            name = if (day == 7) "Full Rest" else "Rest",
            type = DayType.REST,
            exercises = emptyList()
        )
    }
)

private val previewActivePlan = ActivePlanUi(    versionId = "version-2",
    planId = "plan-1",
    name = "Progressive Bodyweight Programme",
    description = "Eight weeks of push, pull and legs work.",
    versionNumber = 2,
    effectiveStart = LocalDate.of(2026, 11, 23),
    effectiveEnd = null,
    durationWeeks = 8,
    programmeWeek = 3,
    workoutDayCount = 2,
    restDayCount = 5,
    exerciseCount = 3
)

private val previewSubmission = PendingSubmission(
    submissionId = "submission-1",
    planName = "Upper Body Strength",
    description = "A four week push and pull block.",
    durationWeeks = 4,
    source = WorkoutPlanSource.FILE_PICKER,
    sourceName = "upper-body.json",
    submittedAt = 1_763_944_000_000L,
    status = SubmissionStatus.PENDING_VALID,
    validationError = null,
    plan = previewDefinition
)

private val previewInvalidSubmission = PendingSubmission(
    submissionId = "submission-2",
    planName = "Broken Plan",
    description = null,
    durationWeeks = 0,
    source = WorkoutPlanSource.SHARE,
    sourceName = "broken.json",
    submittedAt = 1_763_944_000_000L,
    status = SubmissionStatus.PENDING_INVALID,
    validationError = "plan.days[1].exercises[0]: an exercise cannot have both repetitions and a duration.",
    plan = null
)

class NavigationScreensScreenshotTest {
    @PreviewTest
    @Preview(name = "today", widthDp = 411, heightDp = 891)
    @Composable
    fun today() {
        TrailTheme {
            TodayScreen(state = previewState())
        }
    }

    @PreviewTest
    @Preview(name = "week", widthDp = 411, heightDp = 891)
    @Composable
    fun week() {
        TrailTheme {
            WeekScreen(
                state = previewState(),
                onSelectDay = { }
            )
        }
    }

    @PreviewTest
    @Preview(name = "historical-detail", widthDp = 411, heightDp = 891)
    @Composable
    fun historicalDetail() {
        TrailTheme {
            WeekScreen(
                state = previewState().copy(
                    historicalDay = FitTrackStateBuilder.build(
                        records = previewRecords,
                        schedule = previewSchedule,
                        goal = previewGoal,
                        today = previewToday,
                        historyStart = previewToday.minusDays(7),
                        storedLongestStreak = 7,
                        selectedDate = LocalDate.of(2026, 11, 23),
                        exerciseTrackingStart = previewToday
                    )
                ),
                onSelectDay = { },
                onClearHistoricalDate = { }
            )
        }
    }

    @PreviewTest
    @Preview(name = "settings", widthDp = 411, heightDp = 891)
    @Composable
    fun settings() {
        TrailTheme {
            SettingsScreen(
                state = previewState().copy(
                    plan = PlanOverview(
                        active = previewActivePlan,
                        activeDefinition = previewDefinition,
                        upcoming = null,
                        pending = listOf(previewSubmission),
                        hasStoredPlan = true
                    )
                ),
                permissionGranted = true,
                onRequestPermission = { },
                onGoalChange = { },
                onOpenActivePlan = { },
                onOpenEditor = { },
                onOpenPendingSubmissions = { },
                onImportJson = { }
            )
        }
    }

    @PreviewTest
    @Preview(name = "settings-empty-plan", widthDp = 411, heightDp = 891)
    @Composable
    fun settingsWithoutPlan() {
        TrailTheme {
            SettingsScreen(
                state = previewState(),
                permissionGranted = true,
                onRequestPermission = { },
                onGoalChange = { }
            )
        }
    }

    @PreviewTest
    @Preview(name = "active-plan", widthDp = 411, heightDp = 891)
    @Composable
    fun activePlan() {
        TrailTheme {
            ActivePlanScreen(
                active = previewActivePlan,
                definition = previewDefinition
            )
        }
    }

    @PreviewTest
    @Preview(name = "plan-editor", widthDp = 411, heightDp = 891)
    @Composable
    fun planEditor() {
        TrailTheme {
            WorkoutPlanEditorScreen(
                definition = previewDefinition,
                effectiveStart = previewToday,
                today = previewToday
            )
        }
    }

    @PreviewTest
    @Preview(name = "plan-editor-errors", widthDp = 411, heightDp = 891)
    @Composable
    fun planEditorWithErrors() {
        TrailTheme {
            WorkoutPlanEditorScreen(
                definition = previewDefinition.copy(name = ""),
                effectiveStart = previewToday,
                today = previewToday,
                errors = listOf(
                    "The plan needs a name.",
                    "Monday is a workout day without an exercise."
                )
            )
        }
    }

    @PreviewTest
    @Preview(name = "pending-submissions", widthDp = 411, heightDp = 891)
    @Composable
    fun pendingSubmissions() {
        TrailTheme {
            PendingSubmissionsScreen(
                submissions = listOf(previewSubmission, previewInvalidSubmission)
            )
        }
    }

    @PreviewTest
    @Preview(name = "pending-submissions-empty", widthDp = 411, heightDp = 891)
    @Composable
    fun pendingSubmissionsEmpty() {
        TrailTheme {
            PendingSubmissionsScreen(submissions = emptyList())
        }
    }

    @PreviewTest
    @Preview(name = "submission-review", widthDp = 411, heightDp = 891)
    @Composable
    fun submissionReview() {
        TrailTheme {
            SubmissionReviewScreen(
                submission = previewSubmission,
                today = previewToday
            )
        }
    }

    @PreviewTest
    @Preview(name = "submission-review-invalid", widthDp = 411, heightDp = 891)
    @Composable
    fun submissionReviewInvalid() {
        TrailTheme {
            SubmissionReviewScreen(
                submission = previewInvalidSubmission,
                today = previewToday
            )
        }
    }

    @PreviewTest
    @Preview(name = "training-activity", widthDp = 411, heightDp = 891)
    @Composable
    fun trainingActivity() {
        TrailTheme {
            ExerciseActivityScreen(summary = previewActivitySummary())
        }
    }

    @PreviewTest
    @Preview(name = "training-activity-selected", widthDp = 411, heightDp = 891)
    @Composable
    fun trainingActivitySelected() {
        TrailTheme {
            ExerciseActivityScreen(
                summary = previewActivitySummary(),
                selectedDate = previewToday
            )
        }
    }

    @PreviewTest
    @Preview(name = "training-activity-empty", widthDp = 411, heightDp = 891)
    @Composable
    fun trainingActivityEmpty() {
        TrailTheme {
            ExerciseActivityScreen(summary = previewActivitySummary(withHistory = false))
        }
    }

    @PreviewTest
    @Preview(name = "programme-preview", widthDp = 411, heightDp = 891)
    @Composable
    fun programmePreview() {
        TrailTheme {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TrailTheme.colors.background)
                    .padding(horizontal = TrailSpace.screen)
                    .padding(top = TrailSpace.item, bottom = TrailSpace.section)
            ) {
                Text(
                    text = "Programme",
                    style = TrailTheme.typography.body,
                    color = TrailTheme.colors.ink,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(10.dp))
                PlanProgramme(definition = previewDefinition)
            }
        }
    }

    @PreviewTest
    @Preview(name = "submission-approval", widthDp = 411, heightDp = 891)
    @Composable
    fun submissionApproval() {
        TrailTheme {
            SubmissionReviewScreen(
                submission = previewSubmission.copy(plan = previewCompactDefinition),
                today = previewToday,
                selectedEffectiveStart = previewToday.plusDays(1)
            )
        }
    }

    @PreviewTest
    @Preview(name = "json-import", widthDp = 411, heightDp = 891)
    @Composable
    fun jsonImport() {
        TrailTheme {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TrailTheme.colors.background)
                    .padding(horizontal = TrailSpace.screen)
                    .padding(top = TrailSpace.item, bottom = TrailSpace.section)
            ) {
                Text(
                    text = "Import JSON",
                    style = TrailTheme.typography.title,
                    color = TrailTheme.colors.ink,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(modifier = Modifier.height(12.dp))
                ImportJsonCard(onImportJson = { })
                Spacer(modifier = Modifier.height(14.dp))
                PlanFeedbackCard(
                    message = "The file was stored but did not pass validation. " +
                        "plan.days[1].exercises[0]: use either reps or durationSeconds, not both.",
                    onDismiss = { }
                )
            }
        }
    }
}

private fun previewActivitySummary(withHistory: Boolean = true): ExerciseActivitySummary {
    val start = previewToday.minusWeeks(25)
    val days = (0 until 26 * 7).map { offset ->
        val date = start.plusDays(offset.toLong())
        val level = when {
            !withHistory -> ActivityLevel.UNKNOWN
            date.isAfter(previewToday) -> ActivityLevel.UNKNOWN
            date.dayOfWeek.value == 7 -> ActivityLevel.REST
            date.dayOfWeek.value == 6 -> ActivityLevel.NONE
            offset % 5 == 0 -> ActivityLevel.LOW
            offset % 3 == 0 -> ActivityLevel.MEDIUM
            else -> ActivityLevel.HIGH
        }
        ActivityDay(
            date = date,
            level = level,
            prescribed = if (level == ActivityLevel.REST) 0 else 3,
            completed = when (level) {
                ActivityLevel.HIGH -> 3
                ActivityLevel.MEDIUM -> 2
                ActivityLevel.LOW -> 1
                else -> 0
            },
            dayType = if (level == ActivityLevel.REST) DayType.REST else DayType.EXERCISE,
            focus = if (level == ActivityLevel.REST) "Rest" else "Workout"
        )
    }
    return ExerciseActivitySummary(
        days = days,
        start = start,
        end = previewToday,
        workoutsCompleted = days.count { it.level == ActivityLevel.HIGH },
        activeTrainingDays = days.count { it.completed > 0 },
        prescribedExercises = days.sumOf { it.prescribed },
        completedExercises = days.sumOf { it.completed },
        workoutsLast30Days = days.count {
            it.level == ActivityLevel.HIGH && !it.date.isBefore(previewToday.minusDays(29))
        }
    )
}

private fun previewState(): FitTrackUiState {
    val historyStart = previewToday.minusDays(7)
    return FitTrackUiState(
        setupComplete = true,
        goal = previewGoal,
        schedule = previewSchedule,
        today = previewToday,
        historyStartEpochDay = historyStart.toEpochDay(),
        week = WeekPlan.build(
            today = previewToday,
            goal = previewGoal,
            schedule = previewSchedule,
            historyStart = historyStart,
            records = previewRecords,
            exerciseTrackingStart = previewToday
        ),
        todayDay = FitTrackStateBuilder.build(
            records = previewRecords,
            schedule = previewSchedule,
            goal = previewGoal,
            today = previewToday,
            historyStart = historyStart,
            storedLongestStreak = 7,
            selectedDate = previewToday,
            exerciseTrackingStart = previewToday
        )
    )
}
