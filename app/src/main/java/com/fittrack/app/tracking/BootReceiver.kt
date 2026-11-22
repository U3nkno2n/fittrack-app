package com.fittrack.app.tracking

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "Boot event received but ACTIVITY_RECOGNITION is not granted")
            return
        }
        Log.i(TAG, "Starting step tracking after $action")
        ContextCompat.startForegroundService(context, Intent(context, StepTrackingService::class.java))
    }

    companion object {
        private const val TAG = "FitTrack"
    }
}
