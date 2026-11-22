package com.fittrack.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.fittrack.app.domain.CalorieEstimator
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.ui.MainViewModel
import com.fittrack.app.ui.PrototypeUiState
import com.fittrack.app.ui.SetupScreen
import com.fittrack.app.tracking.StepTrackingService
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val setupPreview = BuildConfig.DEBUG &&
            intent?.getBooleanExtra(EXTRA_SETUP_PREVIEW, false) == true
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PrototypeScreen(setupPreview = setupPreview)
                }
            }
        }
    }

    companion object {
        private const val EXTRA_SETUP_PREVIEW = "fittrack.debug.setup_preview"
    }
}

@Composable
private fun PrototypeScreen(setupPreview: Boolean = false, viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var permissionGranted by remember { mutableStateOf(context.hasActivityPermission()) }
    var serviceRequested by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        if (granted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            context.startStepTracking()
            serviceRequested = true
        }
    }

    LaunchedEffect(Unit) {
        if (permissionGranted) {
            context.startStepTracking()
            serviceRequested = true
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
                        serviceRequested = true
                    } else {
                        viewModel.onTrackingUnavailable()
                    }
                }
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
                    serviceRequested = true
                }
            }
        )
    } else {
        TrackingContent(
            state = state,
            permissionGranted = permissionGranted,
            serviceRequested = serviceRequested,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) },
            onRestartTracking = {
                context.startStepTracking()
                serviceRequested = true
            }
        )
    }
}

@Composable
private fun TrackingContent(
    state: PrototypeUiState,
    permissionGranted: Boolean,
    serviceRequested: Boolean,
    onRequestPermission: () -> Unit,
    onRestartTracking: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = "FitTrack", style = MaterialTheme.typography.headlineLarge)
        Text(
            text = "Steps today: ${state.steps} / ${state.goal ?: 0}",
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = "Status: ${state.status.name}",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = if (state.dayType == DayType.REST) {
                "Today is a Rest day. The daily goal still applies."
            } else {
                "Today is an Exercise day."
            },
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = "≈ ${CalorieEstimator.estimatedKcal(state.steps)} kcal estimated",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = "Current streak: ${state.currentStreak} days",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = "Longest streak: ${state.longestStreak} days",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = "Tracking status: ${state.trackingStatus.name}",
            style = MaterialTheme.typography.bodyMedium
        )

        if (!permissionGranted) {
            Text(
                text = "Activity permission is not granted, so step data is unavailable.",
                style = MaterialTheme.typography.bodyMedium
            )
            Button(onClick = onRequestPermission) {
                Text(text = "Allow activity permission")
            }
        } else {
            Text(
                text = "Background step tracking is active.",
                style = MaterialTheme.typography.bodyMedium
            )
            Button(onClick = onRestartTracking) {
                Text(text = "Restart tracking")
            }
        }

        if (serviceRequested) {
            Text(text = "Tracking service requested.", style = MaterialTheme.typography.bodySmall)
        }

        Text(
            text = "Prototype limitation: steps are counted in batches, so steps around midnight may be attributed to the neighbouring day.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

internal fun Context.hasActivityPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) ==
        PackageManager.PERMISSION_GRANTED

internal fun Context.startStepTracking() {
    ContextCompat.startForegroundService(this, Intent(this, StepTrackingService::class.java))
}

private const val PERMISSION_POLL_INTERVAL_MS = 15_000L
