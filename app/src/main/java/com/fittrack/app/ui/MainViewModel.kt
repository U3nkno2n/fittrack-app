package com.fittrack.app.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fittrack.app.SharedDocumentStore
import com.fittrack.app.displayNameOf
import com.fittrack.app.isSupportedWorkoutDocument
import com.fittrack.app.readDocument
import com.fittrack.app.writeDocument
import com.fittrack.app.data.AppDatabase
import com.fittrack.app.data.AppSettings
import com.fittrack.app.data.DailyActivityEntity
import com.fittrack.app.data.ExerciseCompletionEntity
import com.fittrack.app.data.SettingsStore
import com.fittrack.app.data.StepRepository
import com.fittrack.app.domain.ApprovalOutcome
import com.fittrack.app.domain.BodyweightWorkoutSchedule
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.DismissOutcome
import com.fittrack.app.domain.GoalChoices
import com.fittrack.app.domain.PendingSubmission
import com.fittrack.app.domain.RejectionOutcome
import com.fittrack.app.domain.StreakCalculator
import com.fittrack.app.domain.SubmissionOutcome
import com.fittrack.app.domain.SubmissionStatus
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.domain.WorkoutPlanCatalogue
import com.fittrack.app.domain.WorkoutPlanDefinition
import com.fittrack.app.domain.WorkoutPlanEditor
import com.fittrack.app.domain.WorkoutPlanJson
import com.fittrack.app.domain.WorkoutPlanResolver
import com.fittrack.app.domain.WorkoutPlanSource
import com.fittrack.app.domain.asDefinition
import com.fittrack.app.domain.asSchedule
import com.fittrack.app.tracking.markTrackingUnavailable
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: StepRepository = StepRepository(AppDatabase.get(application), SettingsStore(application)),
    private val clock: Clock = Clock.systemDefaultZone()
) : AndroidViewModel(application) {

    private val historicalDate = MutableStateFlow<LocalDate?>(null)

    private val routeStack = MutableStateFlow<List<FitTrackRoute>>(listOf(FitTrackRoute.Root))
    val routes: StateFlow<List<FitTrackRoute>> = routeStack.asStateFlow()

    private val editorState = MutableStateFlow<WorkoutPlanEditorState?>(null)
    val editor: StateFlow<WorkoutPlanEditorState?> = editorState.asStateFlow()

    private val activityChartVisible = MutableStateFlow(false)
    val isActivityChartVisible: StateFlow<Boolean> = activityChartVisible.asStateFlow()

    private val planFeedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = planFeedback.asStateFlow()

    /** The shared documents that this view model already started to import. */
    private val handledShareRequests = HashSet<Long>()

    private val exerciseTrackingBoundary = ExerciseTrackingBoundary(
        scope = viewModelScope,
        candidateEpochDay = currentDate().toEpochDay(),
        initialize = repository::setExerciseTrackingStartEpochDayIfAbsent,
        onFailure = { error -> Log.e(TAG, "Failed to initialize exercise tracking boundary", error) }
    )

    private val appData = combine(
        repository.settingsFlow,
        repository.scheduleFlow,
        repository.dailyRowsFlow,
        repository.exerciseCompletionRowsFlow,
        repository.workoutPlanRepository.catalogueFlow
    ) { settings, schedule, rows, completionRows, catalogue ->
        AppData(settings, schedule, rows, completionRows, catalogue)
    }

    private val resolvedData = combineWithInitializedBoundary(
        source = appData,
        boundary = exerciseTrackingBoundary.values
    ) { data, boundary ->
        data to boundary
    }

    private val withSubmissions = combine(
        resolvedData,
        repository.workoutPlanRepository.pendingFlow
    ) { resolved, submissions ->
        AppStateData(resolved.first, resolved.second, submissions)
    }

    private val source = combine(withSubmissions, historicalDate) { state, requestedDate ->
        state to requestedDate
    }

    val uiState: StateFlow<FitTrackUiState> = source
        .map { (state, requestedDate) ->
            buildState(state.data, state.submissions, state.boundary, requestedDate)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FitTrackUiState())

    init {
        viewModelScope.launch {
            resolvedData.collect { (data, exerciseTrackingStart) ->
                val settings = data.settings
                val goal = settings.goalSteps ?: return@collect
                val historyStart = settings.historyStartEpochDay?.let { LocalDate.ofEpochDay(it) }
                val resolver = resolverFor(data, currentDate())
                val computed = StreakCalculator.longestStreak(
                    records = FitTrackStateComposer.buildRecords(data.rows, data.completionRows),
                    goal = goal,
                    today = currentDate(),
                    historyStart = historyStart,
                    schedule = data.schedule,
                    exerciseTrackingStart = exerciseTrackingStart,
                    planResolver = resolver
                )
                if (computed > settings.longestStreak) {
                    try {
                        repository.raiseLongestStreak(computed)
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (error: Throwable) {
                        Log.e(TAG, "Failed to persist longest streak", error)
                    }
                }
            }
        }
        viewModelScope.launch {
            SharedDocumentStore.requests.collect { requests ->
                requests.forEach { request ->
                    if (!handledShareRequests.add(request.id)) return@forEach
                    val document = request.document
                    if (document == null) {
                        planFeedback.value =
                            "The shared message did not contain a file. " +
                                "Share a FitTrack plan as a JSON file."
                        SharedDocumentStore.consume(request.id)
                    } else {
                        importDocument(
                            uri = document.uri,
                            mimeType = document.mimeType,
                            source = WorkoutPlanSource.SHARE,
                            requestId = request.id
                        )
                    }
                }
            }
        }
    }

    /**
     * Stores the first setup of the app.
     *
     * The training days are not part of the setup, because the workout plan is the only
     * authority of the schedule. The built-in programme is the plan of a new installation until
     * a plan of the user is imported and approved.
     */
    fun completeSetup(goal: Int) {
        viewModelScope.launch {
            if (!GoalChoices.isValid(goal)) return@launch
            persist("setup") {
                repository.saveSetup(goal, BodyweightWorkoutSchedule.asSchedule(), currentDate())
            }
        }
    }

    fun updateGoal(goal: Int) {
        viewModelScope.launch {
            if (!GoalChoices.isValid(goal)) return@launch
            persist("goal update") { repository.updateGoal(goal) }
        }
    }

    fun updateSchedule(schedule: WeeklySchedule) {
        viewModelScope.launch {
            if (!schedule.isComplete) return@launch
            persist("schedule update") { repository.updateSchedule(schedule) }
        }
    }

    fun setDayTypeOverride(date: LocalDate, dayType: DayType?) {
        viewModelScope.launch {
            persist("classification update") { repository.setDayTypeOverride(date, dayType) }
        }
    }

    fun selectDate(date: LocalDate) {
        historicalDate.value = date
    }

    fun clearHistoricalDate() {
        historicalDate.value = null
    }

    fun setExerciseCompleted(date: LocalDate, exerciseId: String, completed: Boolean) {
        viewModelScope.launch {
            val settings = repository.settingsFlow.first()
            val historyStart = settings.historyStartEpochDay?.let { LocalDate.ofEpochDay(it) }
            val today = currentDate()
            if (historyStart == null || date.isBefore(historyStart) || date.isAfter(today)) {
                return@launch
            }
            persist("exercise completion") {
                repository.setExerciseCompleted(date, exerciseId, completed, today)
            }
        }
    }

    fun onTrackingUnavailable() {
        viewModelScope.launch {
            markTrackingUnavailable(repository)
        }
    }

    private suspend fun persist(operation: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            Log.e(TAG, "Failed to persist $operation", error)
        }
    }

    fun showActivityChart() {
        activityChartVisible.value = true
    }

    fun hideActivityChart() {
        activityChartVisible.value = false
    }

    fun openRoute(route: FitTrackRoute) {
        routeStack.value = routeStack.value + route
    }

    fun goBack() {
        val stack = routeStack.value
        if (stack.size > 1) {
            routeStack.value = stack.dropLast(1)
        }
        if (routeStack.value.lastOrNull() != FitTrackRoute.PlanEditor) {
            editorState.value = null
        }
    }

    /**
     * Opens the editor with the plan that is effective today.
     *
     * The built-in programme is the starting point when no stored plan exists, so the editor is
     * always usable.
     */
    fun openEditor() {
        viewModelScope.launch {
            val data = appData.first()
            val today = currentDate()
            val resolver = resolverFor(data, today)
            val version = resolver.activeVersion(today)
            val definition = version?.let { resolver.definitionFor(it) }
                ?: BodyweightWorkoutSchedule.asDefinition()
            editorState.value = WorkoutPlanEditorState(
                definition = definition,
                basePlanId = version?.planId,
                baseDefinition = version?.let { resolver.definitionFor(it) }
                    ?: BodyweightWorkoutSchedule.asDefinition(),
                effectiveStart = today,
                errors = emptyList(),
                saving = false
            )
            openRoute(FitTrackRoute.PlanEditor)
        }
    }

    fun updateEditor(transform: (WorkoutPlanDefinition) -> WorkoutPlanDefinition) {
        val state = editorState.value ?: return
        editorState.value = state.copy(
            definition = transform(state.definition),
            errors = emptyList()
        )
    }

    fun setEditorEffectiveStart(date: LocalDate) {
        val state = editorState.value ?: return
        editorState.value = state.copy(effectiveStart = date, errors = emptyList())
    }

    /**
     * Saves the draft of the editor as a new version.
     *
     * A second tap while the save is running is ignored, so one draft never becomes two
     * versions.
     */
    fun saveEditor() {
        val state = editorState.value ?: return
        if (state.saving) return
        val errors = WorkoutPlanEditor.validate(state.definition)
        if (errors.isNotEmpty()) {
            editorState.value = state.copy(errors = errors)
            return
        }
        editorState.value = state.copy(saving = true, errors = emptyList())
        viewModelScope.launch {
            val today = currentDate()
            val outcome = try {
                repository.workoutPlanRepository.saveEditedPlan(
                    definition = state.definition,
                    effectiveStart = state.effectiveStart,
                    today = today,
                    basePlanId = state.basePlanId,
                    baseDefinition = state.baseDefinition
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                Log.e(TAG, "Failed to save the edited plan", error)
                ApprovalOutcome.Failed("The plan could not be saved. Please try again.")
            }
            when (outcome) {
                is ApprovalOutcome.Approved -> {
                    planFeedback.value =
                        "The plan was saved. It is active from ${state.effectiveStart.format(ISO_DATE)}."
                    editorState.value = null
                    goBack()
                }
                is ApprovalOutcome.Failed -> {
                    editorState.value = editorState.value?.copy(saving = false, errors = listOf(outcome.reason))
                }
            }
        }
    }

    /**
     * Reads a document and hands it to the shared submission pipeline.
     *
     * The document is read away from the main thread, so a large file never blocks the user
     * interface. A document that is not supported, too large or unreadable is reported and never
     * becomes a pending submission.
     */
    fun importDocument(
        uri: Uri,
        mimeType: String?,
        source: WorkoutPlanSource,
        requestId: Long? = null
    ) {
        viewModelScope.launch {
            if (!isSupportedWorkoutDocument(mimeType)) {
                planFeedback.value =
                    "This file type is not supported. Share a FitTrack plan as a JSON file."
                requestId?.let { SharedDocumentStore.consume(it) }
                return@launch
            }
            val context = getApplication<Application>()
            val text = withContext(Dispatchers.IO) { context.readDocument(uri) }
            if (text == null) {
                planFeedback.value =
                    "The file could not be read. A workout plan may be at most " +
                        "${WorkoutPlanJson.MAX_FILE_BYTES / 1024} KB."
                requestId?.let { SharedDocumentStore.consume(it) }
                return@launch
            }
            val name = withContext(Dispatchers.IO) { context.displayNameOf(uri) }
            submitPlan(text, source, name)
            requestId?.let { SharedDocumentStore.consume(it) }
        }
    }

    /**
     * Hands a received document to the shared submission pipeline.
     *
     * Both the Android share route and the file picker end up here, and neither of them can
     * activate a plan.
     */
    fun submitPlan(text: String, source: WorkoutPlanSource, sourceName: String?) {
        viewModelScope.launch {
            val outcome = try {
                repository.workoutPlanRepository.submit(text, source, sourceName)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                Log.e(TAG, "Failed to store the submitted plan", error)
                SubmissionOutcome.Failed(listOf("The plan could not be stored. Please try again."))
            }
            when (outcome) {
                is SubmissionOutcome.Stored -> {
                    val message = when {
                        outcome.duplicate -> "This plan is already waiting for review."
                        outcome.submission.status == SubmissionStatus.PENDING_INVALID ->
                            "The file did not pass validation. Open the pending submissions to see the reason."
                        outcome.submission.status == SubmissionStatus.RECEIVED ->
                            "The plan was received and is still being checked."
                        else -> "Plan received. Review it before it becomes active."
                    }
                    planFeedback.value = message
                }
                is SubmissionOutcome.Failed -> {
                    planFeedback.value = outcome.errors.joinToString("\n")
                }
            }
        }
    }

    fun approveSubmission(submissionId: String, effectiveStart: LocalDate) {
        viewModelScope.launch {
            val outcome = try {
                repository.workoutPlanRepository.approve(
                    submissionId = submissionId,
                    effectiveStart = effectiveStart,
                    today = currentDate()
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                Log.e(TAG, "Failed to approve the submission", error)
                ApprovalOutcome.Failed("The plan could not be activated. Please try again.")
            }
            when (outcome) {
                is ApprovalOutcome.Approved -> {
                    planFeedback.value = "The plan is active from ${effectiveStart.format(ISO_DATE)}."
                    goBack()
                    goBack()
                }
                is ApprovalOutcome.Failed -> {
                    planFeedback.value = outcome.reason
                }
            }
        }
    }

    fun rejectSubmission(submissionId: String) {
        viewModelScope.launch {
            val outcome = try {
                repository.workoutPlanRepository.reject(submissionId)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                Log.e(TAG, "Failed to reject the submission", error)
                RejectionOutcome.Failed("The submission could not be rejected. Please try again.")
            }
            when (outcome) {
                is RejectionOutcome.Rejected -> {
                    planFeedback.value = "The submission was rejected. The active plan did not change."
                    goBack()
                }
                is RejectionOutcome.Failed -> {
                    planFeedback.value = outcome.reason
                }
            }
        }
    }

    /** Removes a submission that cannot be used, for example an invalid document. */
    fun dismissSubmission(submissionId: String) {
        viewModelScope.launch {
            val outcome = try {
                repository.workoutPlanRepository.dismiss(submissionId)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                Log.e(TAG, "Failed to dismiss the submission", error)
                DismissOutcome.Failed("The submission could not be removed. Please try again.")
            }
            when (outcome) {
                is DismissOutcome.Dismissed -> {
                    planFeedback.value = "The submission was removed."
                    goBack()
                }
                is DismissOutcome.Failed -> {
                    planFeedback.value = outcome.reason
                }
            }
        }
    }

    /**
     * The document of a plan that is exported.
     *
     * A plan that does not follow the plan format is never written, so an exported file can
     * always be imported again.
     */
    fun exportDocument(definition: WorkoutPlanDefinition): String? {
        val errors = WorkoutPlanEditor.validate(definition)
        if (errors.isNotEmpty()) {
            planFeedback.value = errors.first()
            return null
        }
        return WorkoutPlanJson.canonicalJson(definition)
    }

    /** Writes an exported plan into the file that the user chose. */
    fun writeExport(uri: Uri, document: String) {
        viewModelScope.launch {
            val written = withContext(Dispatchers.IO) {
                getApplication<Application>().writeDocument(uri, document)
            }
            planFeedback.value = if (written) {
                "The plan was exported."
            } else {
                "The plan could not be written."
            }
        }
    }

    fun dismissPlanFeedback() {
        planFeedback.value = null
    }

    /** Reports a problem of the import route to the user. */
    fun reportPlanFeedback(message: String) {
        planFeedback.value = message
    }

    private fun resolverFor(data: AppData, today: LocalDate): WorkoutPlanResolver =
        FitTrackStateComposer.resolverFor(data.catalogue, data.schedule, today)

    private fun buildState(
        data: AppData,
        submissions: List<PendingSubmission>,
        exerciseTrackingStart: LocalDate,
        requestedDate: LocalDate?
    ): FitTrackUiState = FitTrackStateComposer.compose(
        settings = data.settings,
        schedule = data.schedule,
        rows = data.rows,
        completionRows = data.completionRows,
        catalogue = data.catalogue,
        submissions = submissions,
        exerciseTrackingStart = exerciseTrackingStart,
        requestedDate = requestedDate,
        today = currentDate()
    )

    private fun currentDate(): LocalDate = LocalDate.now(clock)

    private data class AppData(
        val settings: AppSettings,
        val schedule: WeeklySchedule,
        val rows: List<DailyActivityEntity>,
        val completionRows: List<ExerciseCompletionEntity>,
        val catalogue: WorkoutPlanCatalogue
    )

    private data class AppStateData(
        val data: AppData,
        val boundary: LocalDate,
        val submissions: List<PendingSubmission>
    )

    companion object {
        private const val TAG = "FitTrack"
        private val ISO_DATE = java.time.format.DateTimeFormatter.ISO_LOCAL_DATE
    }
}

internal class ExerciseTrackingBoundary(
    scope: CoroutineScope,
    candidateEpochDay: Long,
    initialize: suspend (Long) -> Long,
    private val onFailure: (Throwable) -> Unit = {}
) {
    private val initialized = scope.async {
        try {
            Result.success(LocalDate.ofEpochDay(initialize(candidateEpochDay)))
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            onFailure(error)
            Result.failure(error)
        }
    }

    val values: Flow<LocalDate> = flow {
        val result = initialized.await()
        if (result.isSuccess) {
            emit(result.getOrThrow())
        }
    }
}

internal fun <T, R> combineWithInitializedBoundary(
    source: Flow<T>,
    boundary: Flow<LocalDate>,
    transform: suspend (T, LocalDate) -> R
): Flow<R> = combine(source, boundary, transform)
