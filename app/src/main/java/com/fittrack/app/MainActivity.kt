package com.fittrack.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
import com.fittrack.app.ui.design.TrailTab
import com.fittrack.app.ui.design.TrailTheme
import com.fittrack.app.ui.screens.ActivePlanScreen
import com.fittrack.app.ui.screens.ExerciseActivityScreen
import com.fittrack.app.ui.screens.PendingSubmissionsScreen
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
    val scope = rememberCoroutineScope()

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
            scope.launch {
                submitSharedDocument(
                    context = context,
                    document = SharedDocument(uri, context.contentResolver.getType(uri)),
                    source = WorkoutPlanSource.FILE_PICKER,
                    viewModel = viewModel
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        if (permissionGranted) {
            context.startStepTracking()
        } else {
            viewModel.onTrackingUnavailable()
        }
    }

    LaunchedEffect(Unit) {
        SharedDocumentStore.requests.collect { requests ->
            requests.forEach { request ->
                SharedDocumentStore.consume(request.id)
                val document = request.document
                if (document == null) {
                    viewModel.reportPlanFeedback(
                        "The shared message did not contain a file. " +
                            "Share a FitTrack plan as a JSON file."
                    )
                } else {
                    submitSharedDocument(
                        context = context,
                        document = document,
                        source = WorkoutPlanSource.SHARE,
                        viewModel = viewModel
                    )
                }
            }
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
                        }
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
                        onImportJson = { importLauncher.launch(JSON_MIME_TYPES) }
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
                            onReject = { viewModel.rejectSubmission(submission.submissionId) }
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
                            onImportJson = { importLauncher.launch(JSON_MIME_TYPES) },
                            planFeedback = feedback,
                            onDismissFeedback = viewModel::dismissPlanFeedback,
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
        }
    }
}

/**
 * Reads a shared or picked document and hands it to the shared submission pipeline.
 *
 * Both routes end up in the same place, so a plan can never be activated by the import itself.
 */
private suspend fun submitSharedDocument(
    context: Context,
    document: SharedDocument,
    source: WorkoutPlanSource,
    viewModel: MainViewModel
) {
    if (!isSupportedWorkoutDocument(document.mimeType)) {
        viewModel.reportPlanFeedback(
            "This file type is not supported. Share a FitTrack plan as a JSON file."
        )
        return
    }
    val name = context.displayNameOf(document.uri)
    val text = context.readDocument(document.uri)
    if (text == null) {
        viewModel.reportPlanFeedback(
            "The file could not be read. A workout plan may be at most 512 KB."
        )
        return
    }
    viewModel.submitPlan(text, source, name)
}

internal val JSON_MIME_TYPES = arrayOf("application/json", "text/json", "text/plain", "*/*")

internal fun Context.readDocument(uri: Uri): String? = try {
    contentResolver.openInputStream(uri)?.use { stream ->
        val buffer = ByteArray(MAX_DOCUMENT_BYTES + 1)
        var total = 0
        while (total < buffer.size) {
            val read = stream.read(buffer, total, buffer.size - total)
            if (read <= 0) break
            total += read
        }
        if (total > MAX_DOCUMENT_BYTES) null else String(buffer, 0, total, Charsets.UTF_8)
    }
} catch (error: Exception) {
    Log.w("FitTrack", "The document could not be read", error)
    null
}

internal fun Context.displayNameOf(uri: Uri): String? = try {
    contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }
} catch (error: Exception) {
    null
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

private const val PERMISSION_POLL_INTERVAL_MS = 15_000L
private const val MAX_DOCUMENT_BYTES = 512 * 1024
private val NAV_BAR_SPACE = 78.dp
