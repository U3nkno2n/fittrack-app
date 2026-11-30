package com.fittrack.app.data

import androidx.test.core.app.ApplicationProvider
import com.fittrack.app.domain.ApprovalOutcome
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.DismissOutcome
import com.fittrack.app.domain.ExerciseTarget
import com.fittrack.app.domain.SubmissionStatus
import com.fittrack.app.domain.PlanDayDefinition
import com.fittrack.app.domain.PlanExerciseDefinition
import com.fittrack.app.domain.RejectionOutcome
import com.fittrack.app.domain.SubmissionOutcome
import com.fittrack.app.domain.WorkoutPlanSource
import com.fittrack.app.domain.WorkoutPlanTimeline
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkoutPlanRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val databaseName = "m5_workout_plan_repository.db"
    private lateinit var database: AppDatabase
    private lateinit var repository: WorkoutPlanRepository

    private val today = LocalDate.of(2026, 11, 25)

    @Before
    fun setUp() {
        TestEnvironment.deleteDatabase(context, databaseName)
        database = TestEnvironment.database(context, databaseName)
        repository = WorkoutPlanRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
        TestEnvironment.deleteDatabase(context, databaseName)
    }

    private fun definition(name: String = "Test plan") = com.fittrack.app.domain.WorkoutPlanDefinition(
        name = name,
        description = "A plan for the test.",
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
                        target = ExerciseTarget(sets = 3, repetitions = 10),
                        position = 0
                    )
                )
            )
        ) + (2..7).map { day ->
            PlanDayDefinition(
                dayOfWeek = day,
                name = if (day == 7) "Rest" else "Recovery",
                type = DayType.REST,
                exercises = emptyList()
            )
        }
    )

    private fun document(name: String = "Test plan"): String =
        com.fittrack.app.domain.WorkoutPlanJson.canonicalJson(definition(name))

    @Test
    fun aSubmittedPlanIsStoredAsPendingAndNeverBecomesActive() = runBlocking {
        val outcome = repository.submit(
            text = document(),
            source = WorkoutPlanSource.FILE_PICKER,
            sourceName = "plan.json"
        )

        assertTrue(outcome is SubmissionOutcome.Stored)
        val submission = (outcome as SubmissionOutcome.Stored).submission
        assertEquals(SubmissionStatus.PENDING_VALID, submission.status)
        assertTrue(submission.isApprovable)
        assertTrue(database.workoutPlanDao().activeVersions().isEmpty())
    }

    @Test
    fun theSamePlanIsOnlyStoredOnce() = runBlocking {
        val first = repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json")
        val second = repository.submit(document(), WorkoutPlanSource.SHARE, "plan.json")

        assertTrue((first as SubmissionOutcome.Stored).duplicate.not())
        assertTrue((second as SubmissionOutcome.Stored).duplicate)
        assertEquals(1, repository.pendingFlow.first().size)
    }

    @Test
    fun anInvalidDocumentIsStoredWithItsErrorsAndCanNeverBeApproved() = runBlocking {
        val outcome = repository.submit(
            text = "{ not json",
            source = WorkoutPlanSource.SHARE,
            sourceName = "broken.json"
        )

        val submission = (outcome as SubmissionOutcome.Stored).submission
        assertEquals(SubmissionStatus.PENDING_INVALID, submission.status)
        assertFalse(submission.isApprovable)
        assertNotNull(submission.validationError)

        val approval = repository.approve(submission.submissionId, today, today)
        assertTrue(approval is ApprovalOutcome.Failed)
        assertTrue(database.workoutPlanDao().activeVersions().isEmpty())
    }

    @Test
    fun anApprovedPlanBecomesActiveAndKeepsTheOldPlanUntilTheDayBefore() = runBlocking {
        val firstSubmission = repository.submit(document("First"), WorkoutPlanSource.FILE_PICKER, "first.json")
        val firstId = (firstSubmission as SubmissionOutcome.Stored).submission.submissionId
        repository.approve(firstId, today, today)

        val secondSubmission = repository.submit(document("Second"), WorkoutPlanSource.FILE_PICKER, "second.json")
        val secondId = (secondSubmission as SubmissionOutcome.Stored).submission.submissionId
        val effective = today.plusDays(10)
        val approval = repository.approve(secondId, effective, today)

        assertTrue(approval is ApprovalOutcome.Approved)

        val versions = database.workoutPlanDao().activeVersions()
        assertEquals(2, versions.size)

        val first = versions.single { it.name == "First" }
        val second = versions.single { it.name == "Second" }
        assertEquals(today.toEpochDay(), first.effectiveStartEpochDay)
        assertEquals(effective.minusDays(1).toEpochDay(), first.effectiveEndEpochDay)
        assertEquals(effective.toEpochDay(), second.effectiveStartEpochDay)
        assertNull(second.effectiveEndEpochDay)
    }

    @Test
    fun theApprovedPlanIsTheOneThatIsEffectiveOnItsStartDate() = runBlocking {
        val submission = repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json")
        val id = (submission as SubmissionOutcome.Stored).submission.submissionId
        repository.approve(id, today, today)

        val active = database.workoutPlanDao().activeVersions()
        assertEquals(1, active.size)
        assertEquals("Test plan", active.single().name)
    }

    @Test
    fun anEffectiveDateInThePastIsRejectedAndNothingChanges() = runBlocking {
        val submission = repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json")
        val id = (submission as SubmissionOutcome.Stored).submission.submissionId

        val approval = repository.approve(id, today.minusDays(1), today)

        assertTrue(approval is ApprovalOutcome.Failed)
        assertTrue(database.workoutPlanDao().activeVersions().isEmpty())
    }

    @Test
    fun aRejectedPlanNeverChangesTheActivePlan() = runBlocking {
        val submission = repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json")
        val id = (submission as SubmissionOutcome.Stored).submission.submissionId
        repository.reject(id)

        assertTrue(repository.pendingFlow.first().isEmpty())
        assertTrue(database.workoutPlanDao().activeVersions().isEmpty())

        val approval = repository.approve(id, today, today)
        assertTrue(approval is ApprovalOutcome.Failed)
    }

    @Test
    fun anEditedPlanBecomesANewVersionOfTheSamePlan() = runBlocking {
        val submission = repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json")
        val id = (submission as SubmissionOutcome.Stored).submission.submissionId
        repository.approve(id, today, today)
        val planId = database.workoutPlanDao().activeVersions().single().planId

        val outcome = repository.saveEditedPlan(
            definition = definition("Edited plan"),
            effectiveStart = today.plusDays(7),
            today = today,
            basePlanId = planId
        )

        assertTrue(outcome is ApprovalOutcome.Approved)
        val versions = database.workoutPlanDao().activeVersions()
        assertEquals(2, versions.size)
        assertTrue(versions.all { it.planId == planId })
        assertEquals(setOf(1, 2), versions.map { it.versionNumber }.toSet())
    }

    @Test
    fun theTimelineNeverOverlapsAfterSeveralReplacements() = runBlocking {
        val submission = repository.submit(document("First"), WorkoutPlanSource.FILE_PICKER, "first.json")
        repository.approve(
            (submission as SubmissionOutcome.Stored).submission.submissionId,
            today,
            today
        )

        val second = repository.submit(document("Second"), WorkoutPlanSource.FILE_PICKER, "second.json")
        repository.approve(
            (second as SubmissionOutcome.Stored).submission.submissionId,
            today.plusDays(7),
            today
        )

        val third = repository.submit(document("Third"), WorkoutPlanSource.FILE_PICKER, "third.json")
        repository.approve(
            (third as SubmissionOutcome.Stored).submission.submissionId,
            today.plusDays(14),
            today
        )

        val versions = database.workoutPlanDao().activeVersions()
            .map {
                com.fittrack.app.domain.PlanVersion(
                    versionId = it.versionId,
                    planId = it.planId,
                    versionNumber = it.versionNumber,
                    name = it.name,
                    description = it.description,
                    durationWeeks = it.durationWeeks,
                    effectiveStart = LocalDate.ofEpochDay(it.effectiveStartEpochDay),
                    effectiveEnd = it.effectiveEndEpochDay?.let { day -> LocalDate.ofEpochDay(day) },
                    source = it.source,
                    createdAt = it.createdAt
                )
            }
        assertTrue(WorkoutPlanTimeline.hasNoOverlap(versions))
        assertEquals(3, versions.size)
    }

    @Test
    fun aSnapshotIsWrittenOnceAndNeverRewritten() = runBlocking {
        val submission = repository.submit(document("First"), WorkoutPlanSource.FILE_PICKER, "first.json")
        repository.approve(
            (submission as SubmissionOutcome.Stored).submission.submissionId,
            today,
            today
        )

        // The Sunday before the approval, so the plan was not effective yet.
        val past = today.minusDays(3)
        repository.captureSnapshot(past, today)
        val first = database.workoutSnapshotDao().get(past.toEpochDay())
        assertNotNull(first)
        assertEquals("Full Rest", first?.dayName)
        assertEquals(DayType.REST.name, first?.dayType)

        val second = repository.submit(document("Second"), WorkoutPlanSource.FILE_PICKER, "second.json")
        repository.approve(
            (second as SubmissionOutcome.Stored).submission.submissionId,
            today,
            today
        )
        repository.captureSnapshot(past, today)

        val after = database.workoutSnapshotDao().get(past.toEpochDay())
        assertEquals("Full Rest", after?.dayName)
        assertEquals(first?.capturedAt, after?.capturedAt)
    }

    @Test
    fun aDayInsideThePlanKeepsThePlanOfThatDayInItsSnapshot() = runBlocking {
        val submission = repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json")
        repository.approve(
            (submission as SubmissionOutcome.Stored).submission.submissionId,
            today.plusDays(3),
            today
        )

        // The Monday of the week that starts after the approval.
        val monday = today.plusDays(5)
        repository.captureSnapshot(monday, today.plusDays(10))

        val snapshot = database.workoutSnapshotDao().get(monday.toEpochDay())
        assertNotNull(snapshot)
        assertEquals("Push", snapshot?.dayName)
        assertEquals(DayType.EXERCISE.name, snapshot?.dayType)
        assertEquals(1, database.workoutSnapshotDao().snapshotExercises().size)
    }

    @Test
    fun aDayBeforeThePlanKeepsTheBuiltInProgrammeInItsSnapshot() = runBlocking {
        val submission = repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json")
        repository.approve(
            (submission as SubmissionOutcome.Stored).submission.submissionId,
            today,
            today
        )

        val monday = today.minusDays(2)
        repository.captureSnapshot(monday, today)

        val snapshot = database.workoutSnapshotDao().get(monday.toEpochDay())
        assertNotNull(snapshot)
        assertEquals("Push / Core", snapshot?.dayName)
        assertEquals(DayType.EXERCISE.name, snapshot?.dayType)
    }

    @Test
    fun aSnapshotIsNeverWrittenForTodayOrForTheFuture() = runBlocking {
        repository.captureSnapshot(today, today)
        repository.captureSnapshot(today.plusDays(5), today)

        assertNull(database.workoutSnapshotDao().get(today.toEpochDay()))
        assertNull(database.workoutSnapshotDao().get(today.plusDays(5).toEpochDay()))
    }

    @Test
    fun aFailedApprovalLeavesTheActivePlanUntouched() = runBlocking {
        val submission = repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json")
        val id = (submission as SubmissionOutcome.Stored).submission.submissionId
        repository.approve(id, today, today)
        val before = database.workoutPlanDao().activeVersions()

        val failed = repository.approve("does-not-exist", today, today)

        assertTrue(failed is ApprovalOutcome.Failed)
        val after = database.workoutPlanDao().activeVersions()
        assertEquals(before.size, after.size)
        assertEquals(before.single().versionId, after.single().versionId)
        assertEquals(before.single().status, after.single().status)
    }

    @Test
    fun anApprovedSubmissionLeavesThePendingList() = runBlocking {
        val submission = repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json")
        val id = (submission as SubmissionOutcome.Stored).submission.submissionId

        repository.approve(id, today, today)

        assertTrue(repository.pendingFlow.first().isEmpty())
    }

    @Test
    fun aSubmissionIsApprovedOnlyOnce() = runBlocking {
        val submission = repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json")
        val id = (submission as SubmissionOutcome.Stored).submission.submissionId
        assertTrue(repository.approve(id, today, today) is ApprovalOutcome.Approved)

        val second = repository.approve(id, today, today)

        assertTrue(second is ApprovalOutcome.Failed)
        assertEquals(1, database.workoutPlanDao().activeVersions().size)
    }

    @Test
    fun anApprovedSubmissionCannotBeRejected() = runBlocking {
        val submission = repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json")
        val id = (submission as SubmissionOutcome.Stored).submission.submissionId
        repository.approve(id, today, today)

        val rejection = repository.reject(id)

        assertTrue(rejection is RejectionOutcome.Failed)
        assertEquals(1, database.workoutPlanDao().activeVersions().size)
    }

    @Test
    fun aRejectedSubmissionCannotBeRejectedTwice() = runBlocking {
        val submission = repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json")
        val id = (submission as SubmissionOutcome.Stored).submission.submissionId
        assertTrue(repository.reject(id) is RejectionOutcome.Rejected)

        val second = repository.reject(id)

        assertTrue(second is RejectionOutcome.Failed)
    }

    @Test
    fun anInvalidSubmissionIsRemovedWhenItIsDismissed() = runBlocking {
        val submission = repository.submit("{ not json", WorkoutPlanSource.SHARE, "broken.json")
        val id = (submission as SubmissionOutcome.Stored).submission.submissionId
        assertEquals(1, repository.pendingFlow.first().size)

        val outcome = repository.dismiss(id)

        assertTrue(outcome is DismissOutcome.Dismissed)
        assertTrue(repository.pendingFlow.first().isEmpty())
    }

    @Test
    fun aValidSubmissionIsNeverDismissed() = runBlocking {
        val submission = repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json")
        val id = (submission as SubmissionOutcome.Stored).submission.submissionId

        val outcome = repository.dismiss(id)

        assertTrue(outcome is DismissOutcome.Failed)
        assertEquals(1, repository.pendingFlow.first().size)
    }

    @Test
    fun theSameDocumentIsOnlyStoredOnceEvenWhenItArrivesTwiceAtTheSameTime() = runBlocking {
        val first = async { repository.submit(document(), WorkoutPlanSource.SHARE, "plan.json") }
        val second = async { repository.submit(document(), WorkoutPlanSource.FILE_PICKER, "plan.json") }

        val outcomes = listOf(first.await(), second.await())

        assertEquals(1, outcomes.count { it is SubmissionOutcome.Stored && !it.duplicate })
        assertEquals(1, outcomes.count { it is SubmissionOutcome.Stored && it.duplicate })
        assertEquals(1, repository.pendingFlow.first().size)
    }

    @Test
    fun anImportedPlanMayPrescribeSundayExercises() = runBlocking {
        val sundayPlan = com.fittrack.app.domain.WorkoutPlanDefinition(
            name = "Sunday plan",
            description = null,
            durationWeeks = 4,
            days = listOf(
                PlanDayDefinition(
                    dayOfWeek = 7,
                    name = "Long walk",
                    type = DayType.EXERCISE,
                    exercises = listOf(
                        PlanExerciseDefinition(
                            id = "long-walk",
                            name = "Long walk",
                            target = ExerciseTarget(sets = 1, durationSeconds = 1_500),
                            position = 0
                        )
                    )
                )
            ) + (1..6).map { day ->
                PlanDayDefinition(
                    dayOfWeek = day,
                    name = "Rest",
                    type = DayType.REST,
                    exercises = emptyList()
                )
            }
        )
        val submission = repository.submit(
            com.fittrack.app.domain.WorkoutPlanJson.canonicalJson(sundayPlan),
            WorkoutPlanSource.SHARE,
            "sunday.json"
        )
        val id = (submission as SubmissionOutcome.Stored).submission.submissionId
        repository.approve(id, today, today)

        val sunday = LocalDate.of(2026, 11, 29)
        val resolver = repository.loadCatalogue().resolver(today = today)
        val plan = resolver.resolve(sunday, null)

        assertEquals(DayType.EXERCISE, plan.dayType)
        assertEquals(1, plan.exercises.size)
    }

    @Test
    fun aRenamedExerciseKeepsItsCheckOff() = runBlocking {
        // The Wednesday of the week of the approval, so the plan prescribes an exercise today.
        val base = com.fittrack.app.domain.WorkoutPlanDefinition(
            name = "Test plan",
            description = null,
            durationWeeks = 4,
            days = listOf(
                PlanDayDefinition(
                    dayOfWeek = 3,
                    name = "Push",
                    type = DayType.EXERCISE,
                    exercises = listOf(
                        PlanExerciseDefinition(
                            id = "push-ups",
                            name = "Push-ups",
                            target = ExerciseTarget(sets = 3, repetitions = 10),
                            position = 0
                        )
                    )
                )
            ) + (1..7).filter { it != 3 }.map { day ->
                PlanDayDefinition(
                    dayOfWeek = day,
                    name = "Rest",
                    type = DayType.REST,
                    exercises = emptyList()
                )
            }
        )
        val submission = repository.submit(
            com.fittrack.app.domain.WorkoutPlanJson.canonicalJson(base),
            WorkoutPlanSource.FILE_PICKER,
            "plan.json"
        )
        val id = (submission as SubmissionOutcome.Stored).submission.submissionId
        repository.approve(id, today, today)
        val planId = database.workoutPlanDao().activeVersions().single().planId

        database.exerciseCompletionDao().upsert(
            ExerciseCompletionEntity(
                dateEpochDay = today.toEpochDay(),
                exerciseId = "push-ups",
                completed = true,
                updatedAt = 1L
            )
        )

        val renamed = base.copy(
            name = "Edited plan",
            days = base.days.map { day ->
                day.copy(
                    exercises = day.exercises.map { exercise ->
                        exercise.copy(id = "pushups-renamed", name = "Push-ups")
                    }
                )
            }
        )
        val outcome = repository.saveEditedPlan(
            definition = renamed,
            effectiveStart = today,
            today = today,
            basePlanId = planId,
            baseDefinition = base
        )

        assertTrue(outcome is ApprovalOutcome.Approved)
        val rows = database.exerciseCompletionDao().getRange(today.toEpochDay(), today.toEpochDay())
        assertEquals(1, rows.size)
        assertEquals("pushups-renamed", rows.single().exerciseId)
        assertTrue(rows.single().completed)
    }

    @Test
    fun anEditedPlanOfAMissingPlanIsRefused() = runBlocking {
        val outcome = repository.saveEditedPlan(
            definition = definition("Edited plan"),
            effectiveStart = today,
            today = today,
            basePlanId = "does-not-exist",
            baseDefinition = definition("Test plan")
        )

        assertTrue(outcome is ApprovalOutcome.Failed)
        assertTrue(database.workoutPlanDao().activeVersions().isEmpty())
    }

    @Test
    fun anEditedPlanThatIsInvalidIsNeverStored() = runBlocking {
        val outcome = repository.saveEditedPlan(
            definition = definition("Edited plan").copy(durationWeeks = 0),
            effectiveStart = today,
            today = today
        )

        assertTrue(outcome is ApprovalOutcome.Failed)
        assertTrue(database.workoutPlanDao().activeVersions().isEmpty())
    }

    @Test
    fun anEditedPlanThatStartsInThePastIsRefused() = runBlocking {
        val outcome = repository.saveEditedPlan(
            definition = definition("Edited plan"),
            effectiveStart = today.minusDays(1),
            today = today
        )

        assertTrue(outcome is ApprovalOutcome.Failed)
        assertTrue(database.workoutPlanDao().activeVersions().isEmpty())
    }
}
