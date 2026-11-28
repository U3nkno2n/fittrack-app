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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.ui.MainViewModel
import com.fittrack.app.ui.OpeningAnimation
import com.fittrack.app.ui.SetupScreen
import com.fittrack.app.ui.design.TrailBottomBar
import com.fittrack.app.ui.design.TrailTab
import com.fittrack.app.ui.design.TrailTheme
import com.fittrack.app.ui.screens.SettingsScreen
import com.fittrack.app.ui.screens.TodayScreen
import com.fittrack.app.ui.screens.WeekScreen
import com.fittrack.app.tracking.StepTrackingService
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val setupPreview = BuildConfig.DEBUG &&
            intent?.getBooleanExtra(EXTRA_SETUP_PREVIEW, false) == true
        val coldStart = savedInstanceState == null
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

    companion object {
        private const val EXTRA_SETUP_PREVIEW = "fittrack.debug.setup_preview"
    }
}

@Composable
private fun FitTrackScreen(setupPreview: Boolean = false, viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(TrailTheme.colors.background)
        ) {
            val screenModifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = NAV_BAR_SPACE)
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
                    onSetDayType = { date, dayType -> viewModel.setDayTypeOverride(date, dayType) },
                    onSelectDay = viewModel::selectDate,
                    onClearHistoricalDate = viewModel::clearHistoricalDate,
                    onExerciseToggle = { date, exerciseId, completed ->
                        viewModel.setExerciseCompleted(date, exerciseId, completed)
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
private val NAV_BAR_SPACE = 78.dp
