package com.fittrack.app.tracking

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings

enum class BaselineDecision {
    TRUST,
    DISCARD
}

object SensorBaseline {
    fun decide(
        storedDeviceId: String?,
        currentDeviceId: String,
        lastEventMonoNs: Long,
        currentElapsedRealtimeNs: Long
    ): BaselineDecision = when {
        storedDeviceId != null && storedDeviceId != currentDeviceId -> BaselineDecision.DISCARD
        lastEventMonoNs > currentElapsedRealtimeNs -> BaselineDecision.DISCARD
        else -> BaselineDecision.TRUST
    }
}

object DeviceIdentity {
    @SuppressLint("HardwareIds")
    fun currentId(context: Context): String =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: UNKNOWN

    private const val UNKNOWN = "unknown"
}
