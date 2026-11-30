package com.fittrack.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.fittrack.app.data.AppDatabase
import com.fittrack.app.data.StepRepository
import com.fittrack.app.data.TestEnvironment
import com.fittrack.app.data.TestSettingsStore
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.PlanDayDefinition
import com.fittrack.app.domain.PlanExerciseDefinition
import com.fittrack.app.domain.ExerciseTarget
import com.fittrack.app.domain.SubmissionStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.domain.WorkoutPlanDefinition
import com.fittrack.app.domain.WorkoutPlanJson
import com.fittrack.app.domain.WorkoutPlanSource
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * The import, the export and the save of a workout plan.
 *
 * The view model is the only place where the routes meet, so every failure of a route has to end
 * in a message for the user and never in a plan that became active.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainViewModelPlanTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val databaseName = "m6_view_model_plan.db"
    private val settingsName = "m6_view_model_plan.preferences_pb"
    private val today = LocalDate.of(2026, 11, 25)
    private lateinit var database: AppDatabase
    private lateinit var settingsHolder: TestSettingsStore
    private lateinit var repository: StepRepository
    private lateinit var viewModelStore: ViewModelStore

    private companion object {
        const val STATE_TIMEOUT_MILLIS = 20_000L
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        runBlocking {
            TestEnvironment.deleteDatabase(context, databaseName)
            database = TestEnvironment.database(context, databaseName)
            settingsHolder = TestEnvironment.settings(context, settingsName)
            repository = StepRepository(database, settingsHolder.store)
            viewModelStore = ViewModelStore()
            settingsHolder.store.setGoal(8_000)
            settingsHolder.store.setSetupComplete(true)
            settingsHolder.store.setHistoryStartEpochDayIfAbsent(today.minusDays(7).toEpochDay())
            settingsHolder.store.setExerciseTrackingStartEpochDayIfAbsent(today.toEpochDay())
        }
    }

    @After
    fun tearDown() = runBlocking {
        try {
            viewModelStore.clear()
            database.close()
            settingsHolder.release()
            TestEnvironment.deleteDatabase(context, databaseName)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun anUnsupportedFileTypeIsReportedAndNeverStored() = runBlocking {
        val viewModel = createViewModel()
        val uri = Uri.parse("content://com.fittrack.app/plan.png")
        Shadows.shadowOf(context.contentResolver)
            .registerInputStream(uri, ByteArrayInputStream(ByteArray(8)))

        viewModel.importDocument(uri, "image/png", WorkoutPlanSource.FILE_PICKER)

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.feedback.first { message -> message != null }
        }
        assertTrue(viewModel.feedback.value!!.contains("not supported"))
        assertTrue(repository.workoutPlanRepository.pendingFlow.first().isEmpty())
    }

    @Test
    fun aDocumentThatCannotBeReadIsReportedAndNeverStored() = runBlocking {
        val viewModel = createViewModel()
        val uri = Uri.parse("content://com.fittrack.app/missing.json")

        viewModel.importDocument(uri, "application/json", WorkoutPlanSource.FILE_PICKER)

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.feedback.first { message -> message != null }
        }
        assertTrue(viewModel.feedback.value!!.contains("could not be read"))
        assertTrue(repository.workoutPlanRepository.pendingFlow.first().isEmpty())
    }

    @Test
    fun anImportedDocumentBecomesAPendingSubmission() = runBlocking {
        val viewModel = createViewModel()
        val uri = Uri.parse("content://com.fittrack.app/plan.json")
        registerDocument(uri, WorkoutPlanJson.canonicalJson(plan()))

        viewModel.importDocument(uri, "application/json", WorkoutPlanSource.FILE_PICKER)

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state -> state.plan.pending.isNotEmpty() }
        }
        val submission = viewModel.uiState.value.plan.pending.single()
        assertEquals(SubmissionStatus.PENDING_VALID, submission.status)
        assertTrue(submission.isApprovable)
        assertTrue(database.workoutPlanDao().activeVersions().isEmpty())
    }

    @Test
    fun anInvalidDocumentBecomesAnInvalidPendingSubmission() = runBlocking {
        val viewModel = createViewModel()
        val uri = Uri.parse("content://com.fittrack.app/broken.json")
        registerDocument(uri, "{ not json")

        viewModel.importDocument(uri, "application/json", WorkoutPlanSource.SHARE)

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state -> state.plan.pending.isNotEmpty() }
        }
        val submission = viewModel.uiState.value.plan.pending.single()
        assertEquals(SubmissionStatus.PENDING_INVALID, submission.status)
        assertTrue(viewModel.feedback.value!!.contains("did not pass validation"))
    }

    @Test
    fun theSameDocumentIsNeverStoredTwice() = runBlocking {
        val viewModel = createViewModel()
        val uri = Uri.parse("content://com.fittrack.app/plan.json")
        registerDocument(uri, WorkoutPlanJson.canonicalJson(plan()))

        viewModel.importDocument(uri, "application/json", WorkoutPlanSource.FILE_PICKER)
        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state -> state.plan.pending.isNotEmpty() }
        }
        registerDocument(uri, WorkoutPlanJson.canonicalJson(plan()))
        viewModel.importDocument(uri, "application/json", WorkoutPlanSource.FILE_PICKER)
        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.feedback.first { message -> message != null && message.contains("already") }
        }

        assertEquals(1, repository.workoutPlanRepository.pendingFlow.first().size)
    }

    @Test
    fun anApprovedImportBecomesTheActivePlan() = runBlocking {
        val viewModel = createViewModel()
        val uri = Uri.parse("content://com.fittrack.app/plan.json")
        registerDocument(uri, WorkoutPlanJson.canonicalJson(plan()))

        viewModel.importDocument(uri, "application/json", WorkoutPlanSource.FILE_PICKER)
        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state -> state.plan.pending.isNotEmpty() }
        }
        val submissionId = viewModel.uiState.value.plan.pending.single().submissionId

        viewModel.approveSubmission(submissionId, today)

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state -> state.plan.active != null }
        }
        assertEquals("Test plan", viewModel.uiState.value.plan.active?.name)
        assertTrue(viewModel.uiState.value.plan.pending.isEmpty())
    }

    @Test
    fun anExportedPlanIsADocumentThatCanBeImportedAgain() = runBlocking {
        val viewModel = createViewModel()

        val document = viewModel.exportDocument(plan())

        assertNotNull(document)
        assertEquals(WorkoutPlanJson.canonicalJson(plan()), document)
        assertTrue(WorkoutPlanJson.parse(document!!) is com.fittrack.app.domain.WorkoutPlanParseResult.Valid)
    }

    @Test
    fun anInvalidPlanIsNeverExported() = runBlocking {
        val viewModel = createViewModel()

        val document = viewModel.exportDocument(plan().copy(durationWeeks = 0))

        assertNull(document)
        assertTrue(viewModel.feedback.value!!.contains("programme length"))
    }

    @Test
    fun anExportedPlanIsWrittenIntoTheFileOfTheUser() = runBlocking {
        val viewModel = createViewModel()
        val uri = Uri.parse("content://com.fittrack.app/export.json")
        val target = ByteArrayOutputStream()
        Shadows.shadowOf(context.contentResolver).registerOutputStream(uri, target)
        val document = viewModel.exportDocument(plan())!!

        viewModel.writeExport(uri, document)

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.feedback.first { message -> message != null }
        }
        assertEquals(document, target.toString(Charsets.UTF_8.name()))
        assertTrue(viewModel.feedback.value!!.contains("exported"))
    }

    @Test
    fun aSecondSaveOfTheEditorNeverCreatesASecondVersion() = runBlocking {
        val viewModel = createViewModel()

        viewModel.openEditor()
        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.editor.first { state -> state != null }
        }
        viewModel.saveEditor()
        viewModel.saveEditor()

        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.uiState.first { state -> state.plan.active != null }
        }
        assertEquals(1, database.workoutPlanDao().activeVersions().size)
    }

    @Test
    fun aSavedPlanIsConfirmedWithItsStartDate() = runBlocking {
        val viewModel = createViewModel()

        viewModel.openEditor()
        withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.editor.first { state -> state != null }
        }
        viewModel.saveEditor()

        val message = withTimeout(STATE_TIMEOUT_MILLIS) {
            viewModel.feedback.first { feedback -> feedback != null }
        }!!
        assertTrue(message.contains("saved"))
        assertTrue(message.contains("2026-11-25"))
    }

    private fun registerDocument(uri: Uri, text: String) {
        Shadows.shadowOf(context.contentResolver)
            .registerInputStream(uri, ByteArrayInputStream(text.toByteArray()))
    }

    private fun createViewModel(): MainViewModel {
        val application = context.applicationContext as Application
        val clock = Clock.fixed(Instant.parse("2026-11-25T10:00:00Z"), ZoneOffset.UTC)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                MainViewModel(application, repository, clock) as T
        }
        return ViewModelProvider(viewModelStore, factory).get(MainViewModel::class.java)
    }

    private fun plan(): WorkoutPlanDefinition = WorkoutPlanDefinition(
        name = "Test plan",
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
}
