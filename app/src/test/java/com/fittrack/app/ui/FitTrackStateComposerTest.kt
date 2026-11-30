package com.fittrack.app.ui

import com.fittrack.app.data.AppSettings
import com.fittrack.app.data.DailyActivityEntity
import com.fittrack.app.data.ExerciseCompletionEntity
import com.fittrack.app.domain.DayStatus
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseTarget
import com.fittrack.app.domain.PendingSubmission
import com.fittrack.app.domain.SubmissionStatus
import com.fittrack.app.domain.PlanDay
import com.fittrack.app.domain.PlanDayDefinition
import com.fittrack.app.domain.PlanExercise
import com.fittrack.app.domain.PlanExerciseDefinition
import com.fittrack.app.domain.PlanVersion
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.domain.WorkoutPlanCatalogue
import com.fittrack.app.domain.WorkoutPlanDefinition
import com.fittrack.app.domain.WorkoutPlanSource
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The state that the screens render.
 *
 * The composer is a pure function of the stored data, so the rules of the dashboard, the week
 * and the plan section are checked without a database.
 */
class FitTrackStateComposerTest {

    private val today = LocalDate.of(2026, 11, 28)
    private val historyStart = today.minusDays(10)

    @Test
    fun theStateShowsTodaysDataWhenNoDateIsSelected() {
        val state = compose()

        assertEquals(today, state.selectedDate)
        assertEquals(4_321, state.steps)
        assertNull(state.historicalDay)
        assertNotNull(state.todayDay)
        assertEquals(4_321, state.todayDay?.steps)
    }

    @Test
    fun aSelectedDateShowsThatDateAndKeepsTodaysSnapshot() {
        val state = compose(requestedDate = today.minusDays(2))

        assertEquals(today.minusDays(2), state.selectedDate)
        assertEquals(1_234, state.steps)
        assertNotNull(state.historicalDay)
        assertEquals(today.minusDays(2), state.historicalDay?.date)
        assertEquals(4_321, state.todayDay?.steps)
        assertEquals(today, state.todayDay?.date)
    }

    @Test
    fun aSelectedDateShowsTheExerciseCompletionOfThatDateOnly() {
        val state = compose(requestedDate = today.minusDays(2))

        assertEquals(true, state.exerciseCompletion.states["push-ups"])
        assertNull(state.exerciseCompletion.states["squats"])
        assertEquals(true, state.todayDay?.exerciseCompletion?.states?.get("squats"))
    }

    @Test
    fun theWeekShowsTheSevenDaysOfTheCurrentWeek() {
        val state = compose()

        assertEquals(7, state.week.size)
        assertEquals(today.with(java.time.DayOfWeek.MONDAY), state.week.first().date)
        assertEquals(today.with(java.time.DayOfWeek.MONDAY).plusDays(6), state.week.last().date)
        assertEquals(1, state.week.count { it.isToday })
    }

    @Test
    fun thePendingSubmissionsArePartOfTheState() {
        val submission = PendingSubmission(
            submissionId = "submission-1",
            planName = "Upper body",
            description = null,
            durationWeeks = 4,
            source = WorkoutPlanSource.FILE_PICKER,
            sourceName = "upper.json",
            submittedAt = 0L,
            status = SubmissionStatus.PENDING_VALID,
            validationError = null,
            plan = sampleDefinition()
        )

        val state = compose(submissions = listOf(submission))

        assertEquals(1, state.plan.pending.size)
        assertEquals("Upper body", state.plan.pending.first().planName)
        assertTrue(state.plan.pending.first().isApprovable)
    }

    @Test
    fun anInvalidSubmissionIsNeverApprovable() {
        val submission = PendingSubmission(
            submissionId = "submission-2",
            planName = "Broken",
            description = null,
            durationWeeks = 0,
            source = WorkoutPlanSource.SHARE,
            sourceName = null,
            submittedAt = 0L,
            status = SubmissionStatus.PENDING_INVALID,
            validationError = "plan.days: a plan object is required.",
            plan = null
        )

        val state = compose(submissions = listOf(submission))

        assertFalse(state.plan.pending.first().isApprovable)
        assertEquals("plan.days: a plan object is required.", state.plan.pending.first().validationError)
    }

    @Test
    fun theActivePlanIsReportedWithItsEffectiveDate() {
        val state = compose(catalogue = catalogueWithVersion())

        assertTrue(state.plan.hasStoredPlan)
        assertEquals("Test plan", state.plan.active?.name)
        assertEquals(1, state.plan.active?.versionNumber)
        assertEquals(today, state.plan.active?.effectiveStart)
        assertEquals(1, state.plan.active?.workoutDayCount)
        assertEquals(6, state.plan.active?.restDayCount)
        assertEquals(1, state.plan.active?.exerciseCount)
        assertTrue(state.plan.active?.missingWeekdays.isNullOrEmpty() == true)
    }

    @Test
    fun theWeekShowsTheWorkoutOfTheActivePlan() {
        val state = compose(catalogue = catalogueWithVersion(effectiveStart = historyStart))

        val monday = state.week.first { it.date == today.with(java.time.DayOfWeek.MONDAY) }
        val tuesday = state.week.first { it.date == monday.date.plusDays(1) }

        assertEquals("Push", monday.focus)
        assertEquals(DayType.EXERCISE, monday.dayType)
        assertEquals("Rest", tuesday.focus)
        assertEquals(DayType.REST, tuesday.dayType)
    }

    @Test
    fun aStoredDayOverrideDoesNotChangeTheWeekOfTheActivePlan() {
        val monday = today.with(java.time.DayOfWeek.MONDAY)
        val rows = defaultRows() + DailyActivityEntity(
            dateEpochDay = monday.toEpochDay(),
            steps = 0,
            trackingStatus = TrackingStatus.OK.name,
            classificationEdited = true,
            dayTypeOverride = DayType.REST.name
        )

        val state = compose(rows = rows, catalogue = catalogueWithVersion(effectiveStart = historyStart))

        val day = state.week.first { it.date == monday }
        assertEquals(DayType.EXERCISE, day.dayType)
        assertEquals("Push", day.focus)
    }

    @Test
    fun withoutAStoredPlanTheBuiltInProgrammeIsUsed() {
        val state = compose()

        assertFalse(state.plan.hasStoredPlan)
        assertNull(state.plan.active)
        assertNull(state.plan.activeDefinition)
        assertEquals(DayType.EXERCISE, state.dayType)
    }

    @Test
    fun theActivitySummaryIsBuiltFromTheStoredData() {
        val state = compose()

        val activity = state.activity
        assertNotNull(activity)
        assertTrue(activity!!.days.isNotEmpty())
        assertEquals(today, activity.end)
    }

    @Test
    fun anEmptyHistoryProducesAnEmptyActivitySummary() {
        val state = compose(rows = emptyList(), completionRows = emptyList())

        val activity = state.activity
        assertNotNull(activity)
        assertFalse(activity!!.hasData)
        assertEquals(0, activity.workoutsCompleted)
    }

    @Test
    fun theGoalAppliesToEveryDayOfTheWeek() {
        val monday = today.with(java.time.DayOfWeek.MONDAY)
        val state = compose(schedule = WeeklySchedule.EMPTY.withType(monday.dayOfWeek.value, DayType.REST))

        val restDay = state.week.first { it.date == monday }
        assertEquals(DayType.REST, restDay.dayType)
        assertEquals(DayStatus.MISSED, restDay.status)
    }

    @Test
    fun aFutureDayOfTheWeekStaysUpcoming() {
        val sunday = today.with(java.time.DayOfWeek.MONDAY).plusDays(6)
        val state = compose()

        val upcoming = state.week.first { it.date == sunday }
        assertEquals(DayStatus.FUTURE, upcoming.status)
    }

    private fun compose(
        rows: List<DailyActivityEntity> = defaultRows(),
        completionRows: List<ExerciseCompletionEntity> = defaultCompletionRows(),
        submissions: List<PendingSubmission> = emptyList(),
        catalogue: WorkoutPlanCatalogue = WorkoutPlanCatalogue(),
        schedule: WeeklySchedule = WeeklySchedule.EMPTY,
        requestedDate: LocalDate? = null
    ): FitTrackUiState = FitTrackStateComposer.compose(
        settings = AppSettings(
            goalSteps = 10_000,
            longestStreak = 4,
            setupComplete = true,
            historyStartEpochDay = historyStart.toEpochDay(),
            trackingStartedAt = 0L,
            exerciseTrackingStartEpochDay = historyStart.toEpochDay()
        ),
        schedule = schedule,
        rows = rows,
        completionRows = completionRows,
        catalogue = catalogue,
        submissions = submissions,
        exerciseTrackingStart = historyStart,
        requestedDate = requestedDate,
        today = today
    )

    private fun defaultRows(): List<DailyActivityEntity> = listOf(
        DailyActivityEntity(
            dateEpochDay = today.toEpochDay(),
            steps = 4_321,
            trackingStatus = TrackingStatus.OK.name
        ),
        DailyActivityEntity(
            dateEpochDay = today.minusDays(2).toEpochDay(),
            steps = 1_234,
            trackingStatus = TrackingStatus.OK.name
        )
    )

    private fun defaultCompletionRows(): List<ExerciseCompletionEntity> = listOf(
        ExerciseCompletionEntity(
            dateEpochDay = today.minusDays(2).toEpochDay(),
            exerciseId = "push-ups",
            completed = true
        ),
        ExerciseCompletionEntity(
            dateEpochDay = today.toEpochDay(),
            exerciseId = "squats",
            completed = true
        )
    )

    private fun catalogueWithVersion(effectiveStart: LocalDate = today): WorkoutPlanCatalogue {
        val definition = sampleDefinition()
        val versionId = "version-1"
        return WorkoutPlanCatalogue(
            versions = listOf(
                PlanVersion(
                    versionId = versionId,
                    planId = "plan-1",
                    versionNumber = 1,
                    name = definition.name,
                    description = definition.description,
                    durationWeeks = definition.durationWeeks,
                    effectiveStart = effectiveStart,
                    effectiveEnd = null,
                    source = "EDITOR",
                    createdAt = 0L
                )
            ),
            days = definition.days.map { day ->
                PlanDay(
                    dayId = "day-${day.dayOfWeek}",
                    versionId = versionId,
                    dayOfWeek = day.dayOfWeek,
                    name = day.name,
                    type = day.type,
                    position = day.dayOfWeek,
                    exercises = day.exercises.map { exercise ->
                        PlanExercise(
                            exerciseId = exercise.id,
                            dayId = "day-${day.dayOfWeek}",
                            versionId = versionId,
                            name = exercise.name,
                            description = exercise.description,
                            restSeconds = exercise.restSeconds,
                            target = exercise.target,
                            position = exercise.position,
                            progression = exercise.progression
                        )
                    }
                )
            }
        )
    }

    private fun sampleDefinition(): WorkoutPlanDefinition = WorkoutPlanDefinition(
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
            )
        ) + (2..7).map { day ->
            PlanDayDefinition(
                dayOfWeek = day,
                name = "Rest",
                type = DayType.REST,
                exercises = emptyList()
            )
        }
    )
}
