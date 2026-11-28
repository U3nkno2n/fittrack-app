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
import com.fittrack.app.data.SensorStateEntity
import com.fittrack.app.data.SettingsStore
import com.fittrack.app.data.StepRepository
import com.fittrack.app.data.toEntity
import com.fittrack.app.data.toSnapshot
import com.fittrack.app.domain.TrackingStatus
import kotlinx.coroutines.CancellationException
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
    private lateinit var settingsStore: SettingsStore
    private lateinit var processor: StepEventProcessor
    private lateinit var deviceId: String
    private var foregroundReady = false
    private var trackingStarted = false

    override fun onCreate() {
        super.onCreate()
        settingsStore = SettingsStore(applicationContext)
        repository = StepRepository(AppDatabase.get(this), settingsStore)
        sensorSource = AndroidStepSensorSource(this)
        deviceId = DeviceIdentity.currentId(applicationContext)
        processor = StepEventProcessor(
            scope = serviceScope,
            store = RepositoryStepStore(repository),
            wallClock = System::currentTimeMillis,
            monoClock = SystemClock::elapsedRealtimeNanos,
            onError = { error -> Log.e(TAG, "Failed to persist tracking state during step event", error) }
        )
        Notifications.createChannel(this)
        foregroundReady = ForegroundPromotion(
            permissionGranted = { hasActivityPermission() },
            promote = { startForeground(Notifications.NOTIFICATION_ID, Notifications.build(this)) },
            onFailure = { error -> Log.e(TAG, "Foreground promotion rejected by the platform", error) }
        ).promoteIfAllowed()
        if (foregroundReady) {
            Log.i(TAG, "Service created, foreground notification posted")
        } else {
            Log.w(TAG, "Service created without a foreground notification, tracking cannot start")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (trackingStarted) {
            Log.i(TAG, "Tracking already running, start request ignored")
            return START_STICKY
        }
        if (!foregroundReady || !hasActivityPermission()) {
            Log.w(TAG, "ACTIVITY_RECOGNITION not granted, tracking unavailable")
            shutdownTracking("permission loss")
            return START_NOT_STICKY
        }
        val registered = sensorSource.start { counter, eventTimeNs -> processor.submit(counter, eventTimeNs) }
        if (!registered) {
            Log.w(TAG, "Step counter sensor unavailable or registration failed")
            shutdownTracking("sensor unavailable")
            return START_NOT_STICKY
        }
        trackingStarted = true
        serviceScope.launch {
            persistSafely("session restore") {
                val now = System.currentTimeMillis()
                reconcileTrackingSession(now)
                if (settingsStore.current().sensorDeviceId == null) {
                    settingsStore.setSensorDeviceId(deviceId)
                }
                repository.beginTrackingSession(now)
                repository.backfillTrackingStartedAt()
                repository.setTrackingStatus(Attribution.todayEpochDay(), TrackingStatus.OK)
            }
        }
        startPermissionWatch()
        startHeartbeat()
        Log.i(TAG, "Step counter listener registered")
        return START_STICKY
    }

    private fun shutdownTracking(reason: String) {
        TrackingShutdown(
            stopService = { stopSelf() },
            persist = {
                val now = System.currentTimeMillis()
                reconcileTrackingSession(now)
                markTrackingUnavailable(repository)
                repository.endTrackingSession(now)
            },
            onError = { error -> Log.e(TAG, "Failed to persist tracking state during $reason", error) }
        ).run(shutdownScope)
    }

    private fun startPermissionWatch() {
        serviceScope.launch {
            while (isActive) {
                delay(PERMISSION_CHECK_INTERVAL_MS)
                if (!hasActivityPermission()) {
                    Log.w(TAG, "ACTIVITY_RECOGNITION no longer available, stopping tracking")
                    sensorSource.stop()
                    shutdownTracking("permission loss")
                    break
                }
            }
        }
    }

    private fun startHeartbeat() {
        serviceScope.launch {
            while (isActive) {
                delay(HEARTBEAT_INTERVAL_MS)
                persistSafely("heartbeat") {
                    repository.touchSensorState(System.currentTimeMillis())
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        sensorSource.stop()
        processor.close()
        serviceScope.cancel()
        Log.i(TAG, "Service destroyed")
        super.onDestroy()
    }

    private suspend fun baselineDecision(state: SensorStateEntity?): BaselineDecision {
        if (state == null) return BaselineDecision.TRUST
        return SensorBaseline.decide(
            storedDeviceId = settingsStore.current().sensorDeviceId,
            currentDeviceId = deviceId,
            lastEventMonoNs = state.lastEventMonoNs,
            currentElapsedRealtimeNs = SystemClock.elapsedRealtimeNanos()
        )
    }

    private suspend fun trustedSensorState(): SensorStateEntity? {
        val state = repository.loadSensorState() ?: return null
        return if (baselineDecision(state) == BaselineDecision.TRUST) state else null
    }

    private suspend fun reconcileTrackingSession(nowMs: Long) {
        if (trustedSensorState() == null) {
            Log.w(TAG, "Skipping interruption reconciliation for an unusable tracking baseline")
            return
        }
        val days = repository.reconcileTrackingSession(nowMs)
        if (days.isNotEmpty()) {
            Log.w(TAG, "Tracking interruption detected, marking ${days.size} unobserved day(s) incomplete")
        }
    }

    private suspend fun persistSafely(operation: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            Log.e(TAG, "Failed to persist tracking state during $operation", error)
        }
    }

    private fun hasActivityPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) ==
            PackageManager.PERMISSION_GRANTED

    private inner class RepositoryStepStore(private val repository: StepRepository) : StepStore {
        override suspend fun loadSnapshot(): SensorSnapshot? =
            trustedSensorState()?.toSnapshot()

        override suspend fun applyDecision(decision: StepDecision, snapshot: SensorSnapshot) {
            when (decision) {
                StepDecision.EstablishBaseline -> {
                    Log.i(TAG, "Baseline established at counter=${snapshot.lastRawCounter}")
                    repository.setTrackingStartedAtIfAbsent(System.currentTimeMillis())
                    repository.setHistoryStartEpochDayIfAbsent(Attribution.todayEpochDay())
                    repository.markUntrackedHistoryGap(Attribution.todayEpochDay())
                    val discarded = repository.loadSensorState()?.let { baselineDecision(it) }
                    if (discarded == BaselineDecision.DISCARD_PREVIOUS_BOOT) {
                        Log.w(TAG, "Baseline discarded after a reboot, today is only partially tracked")
                        repository.setTrackingStatus(Attribution.todayEpochDay(), TrackingStatus.PARTIAL)
                    }
                    repository.saveSensorState(snapshot.toEntity())
                    settingsStore.setSensorDeviceId(deviceId)
                }
                is StepDecision.Rebase -> {
                    Log.w(TAG, "Counter reset detected, new epoch baseline at counter=${snapshot.lastRawCounter}")
                    decision.affectedDay?.let { day ->
                        repository.setTrackingStatus(day, TrackingStatus.PARTIAL)
                    }
                    repository.setTrackingStatus(Attribution.todayEpochDay(), TrackingStatus.PARTIAL)
                    repository.saveSensorState(snapshot.toEntity())
                }
                is StepDecision.Count -> {
                    repository.recordSteps(decision.day, decision.delta, snapshot.toEntity())
                    Log.i(TAG, "Recorded +${decision.delta} steps for epochDay=${decision.day}, counter=${snapshot.lastRawCounter}")
                }
                StepDecision.Ignore -> Unit
            }
        }
    }

    companion object {
        private const val TAG = "FitTrack"
        private const val PERMISSION_CHECK_INTERVAL_MS = 60_000L
        private const val HEARTBEAT_INTERVAL_MS = 60_000L

        /**
         * Outlives the service so the availability bookkeeping still finishes after the
         * service has been stopped.
         */
        private val shutdownScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
