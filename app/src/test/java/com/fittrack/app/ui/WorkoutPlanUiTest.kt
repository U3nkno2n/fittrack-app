package com.fittrack.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.fittrack.app.domain.ActivityDay
import com.fittrack.app.domain.ActivityLevel
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseActivitySummary
import com.fittrack.app.domain.ExerciseTarget
import com.fittrack.app.domain.PendingSubmission
import com.fittrack.app.domain.SubmissionStatus
import com.fittrack.app.domain.PlanDayDefinition
import com.fittrack.app.domain.PlanExerciseDefinition
import com.fittrack.app.domain.WorkoutPlanDefinition
import com.fittrack.app.domain.WorkoutPlanSource
import com.fittrack.app.ui.design.TrailTheme
import com.fittrack.app.ui.screens.ActivePlanScreen
import com.fittrack.app.ui.screens.ExerciseActivityScreen
import com.fittrack.app.ui.screens.PendingSubmissionsScreen
import com.fittrack.app.ui.screens.SubmissionReviewScreen
import com.fittrack.app.ui.screens.WorkoutPlanEditorScreen
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The screens of the workout plan.
 *
 * The tests drive the real composables, so the validation states, the empty states and the
 * approval workflow are checked the way the user meets them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class WorkoutPlanUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 11, 25)

    @Test
    fun theEditorShowsTheValidationErrorsOfAnInvalidPlan() {
        composeRule.setContent {
            TrailTheme {
                WorkoutPlanEditorScreen(
                    definition = sampleDefinition(),
                    effectiveStart = today,
                    today = today,
                    errors = listOf("The plan needs a name.", "A plan needs at least one workout day."),
                    onSave = {}
                )
            }
        }

        composeRule.onNodeWithText("The plan cannot be saved yet").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("· The plan needs a name.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("· A plan needs at least one workout day.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theEditorStartsFromTheSavedDefinitionAndReportsEveryChange() {
        var definition = sampleDefinition()
        composeRule.setContent {
            TrailTheme {
                WorkoutPlanEditorScreen(
                    definition = definition,
                    effectiveStart = today,
                    today = today,
                    onChange = { transform -> definition = transform(definition) },
                    onSave = {}
                )
            }
        }

        composeRule.onNodeWithText("Push-ups").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("3 × 12").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("+ Add exercise").performScrollTo().performClick()

        composeRule.runOnIdle {
            assertEquals(2, definition.days.first { it.dayOfWeek == 1 }.exercises.size)
            assertEquals("new-exercise", definition.days.first { it.dayOfWeek == 1 }.exercises.last().id)
        }
    }

    @Test
    fun theEditorOffersTheEffectiveStartDatesOfThePlan() {
        var effectiveStart = today
        composeRule.setContent {
            TrailTheme {
                WorkoutPlanEditorScreen(
                    definition = sampleDefinition(),
                    effectiveStart = effectiveStart,
                    today = today,
                    onEffectiveStartChange = { effectiveStart = it },
                    onSave = {}
                )
            }
        }

        composeRule.onNodeWithText("Today").performScrollTo().performClick()
        composeRule.onNodeWithText("Tomorrow").performScrollTo().performClick()

        composeRule.runOnIdle { assertEquals(today.plusDays(1), effectiveStart) }
    }

    @Test
    fun thePendingSubmissionsScreenExplainsTheEmptyState() {
        composeRule.setContent {
            TrailTheme {
                PendingSubmissionsScreen(submissions = emptyList())
            }
        }

        composeRule.onNodeWithText("Pending submissions").assertIsDisplayed()
        composeRule.onNodeWithText("No plan is waiting for review.").assertIsDisplayed()
        composeRule.onNodeWithText("Import JSON").assertIsDisplayed()
    }

    @Test
    fun thePendingSubmissionsScreenListsAWaitingPlanAndOpensItsReview() {
        var reviewed: String? = null
        composeRule.setContent {
            TrailTheme {
                PendingSubmissionsScreen(
                    submissions = listOf(validSubmission()),
                    onReview = { reviewed = it }
                )
            }
        }

        composeRule.onNodeWithText("Upper Body Strength").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("4 weeks · 1 workout days · 1 rest days · 1 exercises")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Review").performScrollTo().performClick()

        composeRule.runOnIdle { assertEquals("submission-1", reviewed) }
    }

    @Test
    fun thePendingSubmissionsScreenShowsTheErrorsOfAnInvalidPlan() {
        composeRule.setContent {
            TrailTheme {
                PendingSubmissionsScreen(submissions = listOf(invalidSubmission()))
            }
        }

        composeRule.onNodeWithText("Invalid").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("This file did not pass validation, so it can never become a plan.")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("plan.days: a plan object is required.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun anInvalidSubmissionIsRemovedFromThePendingList() {
        var dismissed: String? = null
        composeRule.setContent {
            TrailTheme {
                PendingSubmissionsScreen(
                    submissions = listOf(invalidSubmission()),
                    onDismiss = { dismissed = it }
                )
            }
        }

        composeRule.onNodeWithText("Remove").performScrollTo().performClick()

        composeRule.runOnIdle { assertEquals("submission-2", dismissed) }
    }

    @Test
    fun theReviewScreenShowsTheProposedProgrammeBeforeTheApproval() {
        composeRule.setContent {
            TrailTheme {
                SubmissionReviewScreen(submission = validSubmission(), today = today)
            }
        }

        composeRule.onNodeWithText("Review the proposed programme").assertIsDisplayed()
        composeRule.onNodeWithText("Proposed programme").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Push-ups").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Approve from 25 November 2026").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theReviewScreenApprovesWithTheChosenEffectiveDate() {
        var approved: LocalDate? = null
        composeRule.setContent {
            TrailTheme {
                SubmissionReviewScreen(
                    submission = validSubmission(),
                    today = today,
                    onApprove = { approved = it }
                )
            }
        }

        composeRule.onNodeWithText("Tomorrow").performScrollTo().performClick()
        composeRule.onNodeWithText("Approve from 26 November 2026").performScrollTo().performClick()

        composeRule.runOnIdle { assertEquals(today.plusDays(1), approved) }
    }

    @Test
    fun theReviewScreenRemovesAnInvalidSubmissionWithoutApprovingIt() {
        var approved = false
        var dismissed = false
        composeRule.setContent {
            TrailTheme {
                SubmissionReviewScreen(
                    submission = invalidSubmission(),
                    today = today,
                    onApprove = { approved = true },
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeRule.onNodeWithText("Invalid submission").assertIsDisplayed()
        composeRule.onNodeWithText("Validation errors").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Remove").performScrollTo().performClick()

        composeRule.runOnIdle {
            assertEquals(true, dismissed)
            assertEquals(false, approved)
        }
    }

    @Test
    fun theSaveButtonIsDisabledWhileThePlanIsSaved() {
        composeRule.setContent {
            TrailTheme {
                WorkoutPlanEditorScreen(
                    definition = sampleDefinition(),
                    effectiveStart = today,
                    today = today,
                    saving = true,
                    onSave = {}
                )
            }
        }

        composeRule.onNodeWithText("Saving…").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun theActivePlanScreenShowsTheProgrammeOfTheStoredVersion() {
        composeRule.setContent {
            TrailTheme {
                ActivePlanScreen(
                    active = ActivePlanUi(
                        versionId = "v1",
                        planId = "p1",
                        name = "Upper Body Strength",
                        description = "A four week push and pull block.",
                        versionNumber = 1,
                        effectiveStart = today,
                        effectiveEnd = null,
                        durationWeeks = 4,
                        programmeWeek = 2,
                        workoutDayCount = 1,
                        restDayCount = 1,
                        exerciseCount = 1
                    ),
                    definition = sampleDefinition()
                )
            }
        }

        composeRule.onNodeWithText("Upper Body Strength").assertIsDisplayed()
        composeRule.onNodeWithText("Programme week").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Week 2").assertIsDisplayed()
        composeRule.onNodeWithText("Push-ups").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theActivePlanScreenFallsBackToTheBuiltInProgramme() {
        composeRule.setContent {
            TrailTheme {
                ActivePlanScreen(active = null, definition = null)
            }
        }

        composeRule.onNodeWithText("Bodyweight programme").assertIsDisplayed()
        composeRule.onNodeWithText(
            "The built-in programme is shown in the daily dashboard."
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theActivePlanScreenExportsTheActivePlan() {
        var exported = false
        composeRule.setContent {
            TrailTheme {
                ActivePlanScreen(
                    active = ActivePlanUi(
                        versionId = "v1",
                        planId = "p1",
                        name = "Upper Body Strength",
                        description = null,
                        versionNumber = 1,
                        effectiveStart = today,
                        effectiveEnd = null,
                        durationWeeks = 4,
                        programmeWeek = 2,
                        workoutDayCount = 1,
                        restDayCount = 1,
                        exerciseCount = 1
                    ),
                    definition = sampleDefinition(),
                    onExport = { exported = true }
                )
            }
        }

        composeRule.onNodeWithText("Export JSON").performScrollTo().performClick()

        composeRule.runOnIdle { assertEquals(true, exported) }
    }

    @Test
    fun theActivityScreenShowsTheEmptyStateOfAnEmptyHistory() {
        composeRule.setContent {
            TrailTheme {
                ExerciseActivityScreen(summary = emptySummary())
            }
        }

        composeRule.onNodeWithText("Training activity").assertIsDisplayed()
        composeRule.onNodeWithText("0%").assertIsDisplayed()
        composeRule.onNodeWithText("0 workouts").assertIsDisplayed()
        composeRule.onNodeWithText("No training activity in this period yet.").assertIsDisplayed()
    }

    @Test
    fun theActivityScreenSelectsAnIndividualDate() {
        var selected: LocalDate? = null
        val date = LocalDate.of(2026, 11, 18)
        composeRule.setContent {
            TrailTheme {
                ExerciseActivityScreen(
                    summary = summaryWith(date),
                    onSelectDate = { selected = it }
                )
            }
        }

        composeRule.onNodeWithContentDescription("18 November 2026, workout completed")
            .performClick()

        composeRule.runOnIdle { assertEquals(date, selected) }
    }

    @Test
    fun theActivityScreenMarksTheSelectedDate() {
        val date = LocalDate.of(2026, 11, 18)
        composeRule.setContent {
            TrailTheme {
                ExerciseActivityScreen(
                    summary = summaryWith(date),
                    selectedDate = date
                )
            }
        }

        composeRule.onNodeWithContentDescription("18 November 2026, workout completed")
            .assertIsDisplayed()
    }

    private fun sampleDefinition(): WorkoutPlanDefinition = WorkoutPlanDefinition(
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
            ),
            PlanDayDefinition(
                dayOfWeek = 7,
                name = "Rest",
                type = DayType.REST,
                exercises = emptyList()
            )
        )
    )

    private fun validSubmission(): PendingSubmission = PendingSubmission(
        submissionId = "submission-1",
        planName = "Upper Body Strength",
        description = "A four week push and pull block.",
        durationWeeks = 4,
        source = WorkoutPlanSource.FILE_PICKER,
        sourceName = "upper-body.json",
        submittedAt = 1_763_944_000_000L,
        status = SubmissionStatus.PENDING_VALID,
        validationError = null,
        plan = sampleDefinition()
    )

    private fun invalidSubmission(): PendingSubmission = PendingSubmission(
        submissionId = "submission-2",
        planName = "Broken Plan",
        description = null,
        durationWeeks = 0,
        source = WorkoutPlanSource.SHARE,
        sourceName = "broken.json",
        submittedAt = 1_763_944_000_000L,
        status = SubmissionStatus.PENDING_INVALID,
        validationError = "plan.days: a plan object is required.",
        plan = null
    )

    private fun emptySummary(): ExerciseActivitySummary = ExerciseActivitySummary(
        days = emptyList(),
        start = today.minusWeeks(25),
        end = today
    )

    private fun summaryWith(date: LocalDate): ExerciseActivitySummary = ExerciseActivitySummary(
        days = listOf(
            ActivityDay(
                date = date,
                level = ActivityLevel.HIGH,
                prescribed = 1,
                completed = 1,
                dayType = DayType.EXERCISE,
                focus = "Push"
            )
        ),
        start = date,
        end = today,
        workoutsCompleted = 1,
        activeTrainingDays = 1,
        prescribedExercises = 1,
        completedExercises = 1
    )
}
