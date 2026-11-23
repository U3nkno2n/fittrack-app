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
                persistSafely("permission loss") {
                    val now = System.currentTimeMillis()
                    reconcileTrackingSession(now)
                    markTrackingUnavailable(repository)
                    repository.endTrackingSession(now)
                }
                stopSelf()
            }
            return START_STICKY
        }
        val registered = sensorSource.start { counter, eventTimeNs -> onStepReading(counter, eventTimeNs) }
        if (!registered) {
            Log.w(TAG, "Step counter sensor unavailable or registration failed")
            serviceScope.launch {
                persistSafely("sensor unavailable") {
                    val now = System.currentTimeMillis()
                    reconcileTrackingSession(now)
                    markTrackingUnavailable(repository)
                    repository.endTrackingSession(now)
                }
                stopSelf()
            }
            return START_STICKY
        }
        trackingStarted = true
        serviceScope.launch {
            persistSafely("session restore") {
                val now = System.currentTimeMillis()
                reconcileTrackingSession(now)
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

    private fun startPermissionWatch() {
        serviceScope.launch {
            while (isActive) {
                delay(PERMISSION_CHECK_INTERVAL_MS)
                if (!hasActivityPermission()) {
                    Log.w(TAG, "ACTIVITY_RECOGNITION no longer available, stopping tracking")
                    sensorSource.stop()
                    persistSafely("permission loss") {
                        val now = System.currentTimeMillis()
                        reconcileTrackingSession(now)
                        markTrackingUnavailable(repository)
                        repository.endTrackingSession(now)
                    }
                    stopSelf()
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
        serviceScope.cancel()
        Log.i(TAG, "Service destroyed")
        super.onDestroy()
    }

    private fun onStepReading(counter: Float, eventTimeNs: Long) {
        serviceScope.launch {
            persistSafely("step event") {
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
                        repository.markUntrackedHistoryGap(Attribution.todayEpochDay())
                        repository.saveSensorState(snapshot.toEntity())
                    }
                    is StepDecision.Rebase -> {
                        Log.w(TAG, "Counter reset detected, new epoch baseline at counter=$counter")
                        decision.affectedDay?.let { day ->
                            repository.setTrackingStatus(day, TrackingStatus.PARTIAL)
                        }
                        repository.setTrackingStatus(Attribution.todayEpochDay(), TrackingStatus.PARTIAL)
                        repository.saveSensorState(snapshot.toEntity())
                    }
                    is StepDecision.Count -> {
                        repository.recordSteps(decision.day, decision.delta, snapshot.toEntity())
                        Log.i(TAG, "Recorded +${decision.delta} steps for epochDay=${decision.day}, counter=$counter")
                    }
                    StepDecision.Ignore -> return@persistSafely
                }
                timeBase = TimeBase(SystemClock.elapsedRealtimeNanos(), System.currentTimeMillis())
            }
        }
    }

    private suspend fun reconcileTrackingSession(nowMs: Long) {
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

    companion object {
        private const val TAG = "FitTrack"
        private const val PERMISSION_CHECK_INTERVAL_MS = 60_000L
        private const val HEARTBEAT_INTERVAL_MS = 60_000L
    }
}
