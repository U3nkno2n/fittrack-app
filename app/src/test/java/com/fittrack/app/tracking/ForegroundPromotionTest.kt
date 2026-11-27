package com.fittrack.app.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundPromotionTest {
    @Test
    fun promotionIsSkippedWithoutPermission() {
        var promoted = false
        val result = ForegroundPromotion(
            permissionGranted = { false },
            promote = { promoted = true }
        ).promoteIfAllowed()

        assertFalse(result)
        assertFalse(promoted)
    }

    @Test
    fun promotionSucceedsWithPermission() {
        var promoted = false
        val result = ForegroundPromotion(
            permissionGranted = { true },
            promote = { promoted = true }
        ).promoteIfAllowed()

        assertTrue(result)
        assertTrue(promoted)
    }

    @Test
    fun deniedPermissionDoesNotCrashTheService() {
        val failures = mutableListOf<Throwable>()
        val result = ForegroundPromotion(
            permissionGranted = { true },
            promote = { throw SecurityException("health type requires ACTIVITY_RECOGNITION") },
            onFailure = { failures += it }
        ).promoteIfAllowed()

        assertFalse(result)
        assertEquals(1, failures.size)
    }

    @Test
    fun rejectedPromotionDoesNotCrashTheService() {
        val failures = mutableListOf<Throwable>()
        val result = ForegroundPromotion(
            permissionGranted = { true },
            promote = { throw IllegalStateException("startForegroundService not allowed") },
            onFailure = { failures += it }
        ).promoteIfAllowed()

        assertFalse(result)
        assertEquals(1, failures.size)
    }
}
