package com.fittrack.app.tracking

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.fittrack.app.data.AppDatabase
import com.fittrack.app.data.SettingsStore
import com.fittrack.app.data.StepRepository
import com.fittrack.app.data.toEntity
import com.fittrack.app.data.toSnapshot
import com.fittrack.app.domain.TrackingStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class StepTrackingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var sensorSource: StepSensorSource
    private lateinit var repository: StepRepository
    private var timeBase = TimeBase(SystemClock.elapsedRealtimeNanos(), System.currentTimeMillis())
    private var trackingStarted = false

    override fun onCreate() {
        super.onCreate()
        repository = StepRepository(AppDatabase.get(this), SettingsStore(applicationContext))
        sensorSource = AndroidStepSensorSource(this)
        Notifications.createChannel(this)
        startForeground(Notifications.NOTIFICATION_ID, Notifications.build(this))
        Log.i(TAG, "Service created, foreground notification posted")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (trackingStarted) {
            Log.i(TAG, "Tracking already running, start request ignored")
            return START_STICKY
        }
        if (!hasActivityPermission()) {
            Log.w(TAG, "ACTIVITY_RECOGNITION not granted, tracking unavailable")
            serviceScope.launch {
                repository.setTrackingStatus(Attribution.todayEpochDay(), TrackingStatus.NO_DATA)
            }
            stopSelf()
            return START_STICKY
        }
        val registered = sensorSource.start { counter, eventTimeNs -> onStepReading(counter, eventTimeNs) }
        if (!registered) {
            Log.w(TAG, "Step counter sensor unavailable or registration failed")
            serviceScope.launch {
                repository.setTrackingStatus(Attribution.todayEpochDay(), TrackingStatus.NO_DATA)
            }
            stopSelf()
            return START_STICKY
        }
        trackingStarted = true
        serviceScope.launch {
            repository.setTrackingStatus(Attribution.todayEpochDay(), TrackingStatus.OK)
        }
        startPermissionWatch()
        Log.i(TAG, "Step counter listener registered")
        return START_STICKY
    }

    private fun startPermissionWatch() {
        serviceScope.launch {
            while (isActive) {
                delay(PERMISSION_CHECK_INTERVAL_MS)
                if (!hasActivityPermission()) {
                    Log.w(TAG, "ACTIVITY_RECOGNITION no longer available, stopping tracking")
                    sensorSource.stop()
                    markTrackingUnavailable(repository)
                    stopSelf()
                    break
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        sensorSource.stop()
        serviceScope.cancel()
        Log.i(TAG, "Service destroyed")
        super.onDestroy()
    }

    private fun onStepReading(counter: Float, eventTimeNs: Long) {
        serviceScope.launch {
            val previous = repository.loadSensorState()?.toSnapshot()
            val wallMs = timeBase.wallMsOf(eventTimeNs)
            val decision = StepAccumulator.decide(previous, counter, eventTimeNs, wallMs)
            val snapshot = SensorSnapshot(
                epochId = when {
                    previous == null -> System.currentTimeMillis()
                    decision is StepDecision.Rebase -> System.currentTimeMillis()
                    else -> previous.epochId
                },
                lastRawCounter = counter,
                lastEventMonoNs = eventTimeNs,
                lastEventWallMs = wallMs,
                anchorMonoNs = timeBase.anchorMonoNs,
                anchorWallMs = timeBase.anchorWallMs,
                zoneId = Attribution.currentZoneId(),
                lastSyncAt = System.currentTimeMillis()
            )
            when (decision) {
                StepDecision.EstablishBaseline -> {
                    Log.i(TAG, "Baseline established at counter=$counter")
                    repository.setTrackingStartedAtIfAbsent(System.currentTimeMillis())
                    repository.setHistoryStartEpochDayIfAbsent(Attribution.todayEpochDay())
                }
                is StepDecision.Rebase -> {
                    Log.w(TAG, "Counter reset detected, new epoch baseline at counter=$counter")
                    decision.affectedDay?.let { day ->
                        repository.setTrackingStatus(day, TrackingStatus.PARTIAL)
                    }
                    repository.setTrackingStatus(Attribution.todayEpochDay(), TrackingStatus.PARTIAL)
                }
                is StepDecision.Count -> {
                    repository.addSteps(decision.day, decision.delta)
                    Log.i(TAG, "Recorded +${decision.delta} steps for epochDay=${decision.day}, counter=$counter")
                }
                StepDecision.Ignore -> return@launch
            }
            repository.saveSensorState(snapshot.toEntity())
            timeBase = TimeBase(SystemClock.elapsedRealtimeNanos(), System.currentTimeMillis())
        }
    }

    private fun hasActivityPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) ==
            PackageManager.PERMISSION_GRANTED

    companion object {
        private const val TAG = "FitTrack"
        private const val PERMISSION_CHECK_INTERVAL_MS = 60_000L
    }
}
