package com.fittrack.app.ui

import android.content.Context
import android.provider.Settings

object MotionPreference {
    fun animationsEnabled(context: Context): Boolean =
        shouldAnimate(animatorDurationScale(context))

    fun shouldAnimate(animatorDurationScale: Float): Boolean = animatorDurationScale > 0f

    private fun animatorDurationScale(context: Context): Float = try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
    } catch (error: RuntimeException) {
        1f
    }
}
