package com.fittrack.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fittrack.app.domain.WorkoutPlanSource
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.ui.FitTrackRoute
import com.fittrack.app.ui.MainViewModel
import com.fittrack.app.ui.OpeningAnimation
import com.fittrack.app.ui.SetupScreen
import com.fittrack.app.ui.design.TrailBottomBar
import com.fittrack.app.ui.design.TrailSpace
import com.fittrack.app.ui.design.TrailTab
import com.fittrack.app.ui.design.TrailTheme
import com.fittrack.app.ui.screens.ActivePlanScreen
import com.fittrack.app.ui.screens.ExerciseActivityScreen
import com.fittrack.app.ui.screens.PendingSubmissionsScreen
import com.fittrack.app.ui.screens.PlanFeedbackCard
import com.fittrack.app.ui.screens.SettingsScreen
import com.fittrack.app.ui.screens.SubmissionReviewScreen
import com.fittrack.app.ui.screens.TodayScreen
import com.fittrack.app.ui.screens.WeekScreen
import com.fittrack.app.ui.screens.WorkoutPlanEditorScreen
import com.fittrack.app.tracking.StepTrackingService
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val setupPreview = BuildConfig.DEBUG &&
            intent?.getBooleanExtra(EXTRA_SETUP_PREVIEW, false) == true
        val coldStart = savedInstanceState == null
        restoreSharedDocuments(savedInstanceState)
        handleSharedDocument(intent)
        setContent {
            MaterialTheme {
                TrailTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = TrailTheme.colors.background
                    ) {
                        OpeningAnimation(play = coldStart) {
                            FitTrackScreen(setupPreview = setupPreview)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSharedDocument(intent)
    }

    /**
     * Keeps the documents that are still waiting for the import.
     *
     * The documents of a share intent survive a rotation and a process death, so an import is
     * never lost when the app is recreated.
     */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val documents = SharedDocumentStore.pendingDocuments().mapNotNull { it.document }
        if (documents.isEmpty()) return
        outState.putStringArrayList(
            EXTRA_SHARED_URIS,
            ArrayList(documents.map { it.uri.toString() })
        )
        outState.putStringArrayList(
            EXTRA_SHARED_TYPES,
            ArrayList(documents.map { it.mimeType ?: "" })
        )
    }

    /** Puts the documents of a recreated activity back into the queue. */
    private fun restoreSharedDocuments(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) return
        val uris = savedInstanceState.getStringArrayList(EXTRA_SHARED_URIS) ?: return
        val types = savedInstanceState.getStringArrayList(EXTRA_SHARED_TYPES) ?: arrayListOf()
        SharedDocumentStore.restore(
            uris.mapIndexed { index, uri ->
                SharedIntentRequest(
                    id = index.toLong(),
                    document = SharedDocument(
                        uri = uri.toUri(),
                        mimeType = types.getOrNull(index)?.takeIf { it.isNotEmpty() }
                    )
                )
            }
        )
    }

    private fun handleSharedDocument(intent: Intent?) {
        when (val shared = extractSharedIntent(intent)) {
            is SharedIntent.Document -> {
                SharedDocumentStore.publish(shared.document.uri, shared.document.mimeType)
                clearSharedPayload(intent)
            }

            SharedIntent.MissingFile -> {
                SharedDocumentStore.publishMissingFile()
                clearSharedPayload(intent)
            }

            SharedIntent.NotShared -> Unit
        }
    }

    /**
     * Marks the shared payload of the intent as read.
     *
     * The activity is recreated on a configuration change and the same intent is delivered
     * again. Without this the same file would be imported a second time.
     */
    private fun clearSharedPayload(intent: Intent?) {
        intent?.putExtra(EXTRA_SHARED_HANDLED, true)
    }

    companion object {
        private const val EXTRA_SETUP_PREVIEW = "fittrack.debug.setup_preview"
        private const val EXTRA_SHARED_URIS = "com.fittrack.app.SHARED_URIS"
        private const val EXTRA_SHARED_TYPES = "com.fittrack.app.SHARED_TYPES"
    }
}

@Composable
private fun FitTrackScreen(setupPreview: Boolean = false, viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val routes by viewModel.routes.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val chartVisible by viewModel.isActivityChartVisible.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    var permissionGranted by remember { mutableStateOf(context.hasActivityPermission()) }
    var notificationGranted by remember { mutableStateOf(context.hasNotificationPermission()) }
    var tab by rememberSaveable { mutableStateOf(TrailTab.TODAY) }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationGranted = granted
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        if (granted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            context.startStepTracking()
        } else {
            viewModel.onTrackingUnavailable()
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importDocument(
                uri = uri,
                mimeType = context.contentResolver.getType(uri),
                source = WorkoutPlanSource.FILE_PICKER
            )
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) {
            viewModel.reportPlanFeedback("The export was cancelled.")
            return@rememberLauncherForActivityResult
        }
        val definition = state.plan.activeDefinition
        if (definition == null) {
            viewModel.reportPlanFeedback("There is no plan to export.")
            return@rememberLauncherForActivityResult
        }
        // The document is built again, so the export also works when the screen was recreated
        // while the file picker was open.
        val document = viewModel.exportDocument(definition)
        if (document != null) {
            viewModel.writeExport(uri, document)
        }
    }

    val startExport: (String) -> Unit = { name ->
        if (state.plan.activeDefinition == null) {
            viewModel.reportPlanFeedback(
                "There is no custom plan to export yet. The built-in programme is not a plan file."
            )
        } else {
            exportLauncher.launch(exportFileName(name))
        }
    }

    LaunchedEffect(Unit) {
        if (permissionGranted) {
            context.startStepTracking()
        } else {
            viewModel.onTrackingUnavailable()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                val grantedNow = context.hasActivityPermission()
                if (grantedNow != permissionGranted) {
                    permissionGranted = grantedNow
                    if (grantedNow) {
                        context.startStepTracking()
                    } else {
                        viewModel.onTrackingUnavailable()
                    }
                }
                notificationGranted = context.hasNotificationPermission()
                delay(PERMISSION_POLL_INTERVAL_MS)
            }
        }
    }

    if (setupPreview) {
        SetupScreen(
            schedule = WeeklySchedule.EMPTY,
            permissionGranted = permissionGranted,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) },
            onSave = { goal, schedule ->
                Log.i("FitTrack", "Setup preview save invoked: goal=$goal days=${schedule.byDayOfWeek.size}")
            }
        )
    } else if (!state.setupComplete) {
        SetupScreen(
            schedule = state.schedule,
            permissionGranted = permissionGranted,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) },
            onSave = { goal, schedule ->
                viewModel.completeSetup(goal, schedule)
                if (permissionGranted) {
                    context.startStepTracking()
                }
            }
        )
    } else {
        val route = routes.last()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(TrailTheme.colors.background)
        ) {
            val screenModifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = NAV_BAR_SPACE)
            when (route) {
                FitTrackRoute.ActivePlan -> {
                    BackHandler { viewModel.goBack() }
                    ActivePlanScreen(
                        active = state.plan.active,
                        definition = state.plan.activeDefinition,
                        modifier = screenModifier,
                        onBack = { viewModel.goBack() },
                        onManage = {
                            viewModel.goBack()
                            viewModel.openEditor()
                        },
                        onExport = { startExport(state.plan.active?.name ?: "fittrack-plan") }
                    )
                }

                FitTrackRoute.PlanEditor -> {
                    BackHandler { viewModel.goBack() }
                    val draft = editor
                    if (draft == null) {
                        LaunchedEffect(Unit) { viewModel.goBack() }
                    } else {
                        WorkoutPlanEditorScreen(
                            definition = draft.definition,
                            effectiveStart = draft.effectiveStart,
                            today = state.today,
                            errors = draft.errors,
                            saving = draft.saving,
                            modifier = screenModifier,
                            onChange = { transform -> viewModel.updateEditor(transform) },
                            onEffectiveStartChange = { date -> viewModel.setEditorEffectiveStart(date) },
                            onSave = { viewModel.saveEditor() },
                            onBack = { viewModel.goBack() }
                        )
                    }
                }

                FitTrackRoute.PendingSubmissions -> {
                    BackHandler { viewModel.goBack() }
                    PendingSubmissionsScreen(
                        submissions = state.plan.pending,
                        modifier = screenModifier,
                        onBack = { viewModel.goBack() },
                        onReview = { submissionId ->
                            viewModel.openRoute(FitTrackRoute.SubmissionReview(submissionId))
                        },
                        onDismiss = { submissionId -> viewModel.dismissSubmission(submissionId) },
                        onImportJson = { importLauncher.launch(SUPPORTED_WORKOUT_MIME_TYPES) }
                    )
                }

                is FitTrackRoute.SubmissionReview -> {
                    BackHandler { viewModel.goBack() }
                    val submission = state.plan.pending.firstOrNull { it.submissionId == route.submissionId }
                    if (submission == null) {
                        LaunchedEffect(Unit) { viewModel.goBack() }
                    } else {
                        SubmissionReviewScreen(
                            submission = submission,
                            today = state.today,
                            modifier = screenModifier,
                            onBack = { viewModel.goBack() },
                            onApprove = { date -> viewModel.approveSubmission(submission.submissionId, date) },
                            onReject = { viewModel.rejectSubmission(submission.submissionId) },
                            onDismiss = { viewModel.dismissSubmission(submission.submissionId) }
                        )
                    }
                }

                FitTrackRoute.Root -> {
                    when (tab) {
                        TrailTab.TODAY -> TodayScreen(
                            state = state,
                            onExerciseToggle = { date, exerciseId, completed ->
                                viewModel.setExerciseCompleted(date, exerciseId, completed)
                            },
                            modifier = screenModifier
                        )
                        TrailTab.WEEK -> WeekScreen(
                            state = state,
                            onSetDayType = { date, dayType ->
                                viewModel.setDayTypeOverride(date, dayType)
                            },
                            onSelectDay = viewModel::selectDate,
                            onClearHistoricalDate = viewModel::clearHistoricalDate,
                            onExerciseToggle = { date, exerciseId, completed ->
                                viewModel.setExerciseCompleted(date, exerciseId, completed)
                            },
                            showActivityChart = chartVisible,
                            onOpenActivityChart = viewModel::showActivityChart,
                            onCloseActivityChart = viewModel::hideActivityChart,
                            activityChart = {
                                state.activity?.let { summary ->
                                    ExerciseActivityScreen(
                                        summary = summary,
                                        modifier = screenModifier,
                                        selectedDate = state.selectedDate,
                                        onBack = viewModel::hideActivityChart,
                                        onSelectDate = { date ->
                                            viewModel.hideActivityChart()
                                            viewModel.selectDate(date)
                                        }
                                    )
                                }
                            },
                            modifier = screenModifier
                        )
                        TrailTab.SETTINGS -> SettingsScreen(
                            state = state,
                            permissionGranted = permissionGranted,
                            notificationsBlocked = !notificationGranted,
                            onRequestPermission = { permissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) },
                            onOpenNotificationSettings = { context.openNotificationSettings() },
                            onGoalChange = { goal -> viewModel.updateGoal(goal) },
                            onScheduleChange = { schedule -> viewModel.updateSchedule(schedule) },
                            onOpenActivePlan = { viewModel.openRoute(FitTrackRoute.ActivePlan) },
                            onOpenEditor = { viewModel.openEditor() },
                            onOpenPendingSubmissions = { viewModel.openRoute(FitTrackRoute.PendingSubmissions) },
                            onImportJson = { importLauncher.launch(SUPPORTED_WORKOUT_MIME_TYPES) },
                            onExportJson = { startExport(state.plan.active?.name ?: "fittrack-plan") },
                            modifier = screenModifier
                        )
                    }
                    TrailBottomBar(
                        selected = tab,
                        onSelect = { selected -> tab = selected },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                    )
                }
            }

            if (feedback != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = TrailSpace.screen, vertical = TrailSpace.item)
                ) {
                    PlanFeedbackCard(
                        message = feedback!!,
                        onDismiss = viewModel::dismissPlanFeedback
                    )
                }
            }
        }
    }
}

internal fun Context.hasActivityPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) ==
        PackageManager.PERMISSION_GRANTED

internal fun Context.hasNotificationPermission(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

internal fun Context.openNotificationSettings() {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    runCatching { startActivity(intent) }
}

internal fun Context.startStepTracking() {
    try {
        ContextCompat.startForegroundService(this, Intent(this, StepTrackingService::class.java))
    } catch (error: RuntimeException) {
        Log.w("FitTrack", "Step tracking could not be started right now", error)
    }
}

/**
 * The name of the exported plan file.
 *
 * A plan name may hold characters that a file name must not contain, for example a slash, so
 * they are replaced before the file picker is opened.
 */
internal fun exportFileName(planName: String): String {
    val cleaned = planName
        .replace(Regex("[\\\\/:*?\"<>|]"), "-")
        .replace(Regex("\\s+"), " ")
        .trim()
        .trim('.')
    val shortened = cleaned.take(MAX_EXPORT_NAME_LENGTH).trim()
    val base = if (shortened.any { character -> character.isLetterOrDigit() }) {
        shortened
    } else {
        "fittrack-plan"
    }
    return "$base.json"
}

private const val MAX_EXPORT_NAME_LENGTH = 60
private const val PERMISSION_POLL_INTERVAL_MS = 15_000L
private val NAV_BAR_SPACE = 78.dp
