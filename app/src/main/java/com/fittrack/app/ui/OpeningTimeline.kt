package com.fittrack.app.ui

import kotlin.math.pow

object OpeningTimeline {
    const val TOTAL_DURATION_MS = 1_650L
    const val APPEAR_START_MS = 0L
    const val APPEAR_END_MS = 320L
    const val DRAW_START_MS = 260L
    const val DRAW_END_MS = 1_150L
    const val SWORD_FADE_OUT_START_MS = 900L
    const val SWORD_FADE_OUT_END_MS = 1_150L
    const val OPEN_START_MS = 1_150L
    const val OPEN_END_MS = 1_650L

    fun appearAlpha(elapsedMs: Long): Float = ramp(elapsedMs, APPEAR_START_MS, APPEAR_END_MS)

    fun bladeExtension(elapsedMs: Long): Float = ramp(elapsedMs, DRAW_START_MS, DRAW_END_MS)

    fun swordAlpha(elapsedMs: Long): Float =
        appearAlpha(elapsedMs) * (1f - ramp(elapsedMs, SWORD_FADE_OUT_START_MS, SWORD_FADE_OUT_END_MS))

    fun openProgress(elapsedMs: Long): Float = ramp(elapsedMs, OPEN_START_MS, OPEN_END_MS)

    fun isFinished(elapsedMs: Long): Boolean = elapsedMs >= TOTAL_DURATION_MS

    private fun ramp(elapsedMs: Long, startMs: Long, endMs: Long): Float {
        if (elapsedMs <= startMs) return 0f
        if (elapsedMs >= endMs) return 1f
        val t = (elapsedMs - startMs).toFloat() / (endMs - startMs).toFloat()
        return easeInOut(t)
    }

    private fun easeInOut(t: Float): Float =
        if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3f) / 2f
}
