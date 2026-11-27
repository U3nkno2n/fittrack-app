package com.fittrack.app.tracking

class ForegroundPromotion(
    private val permissionGranted: () -> Boolean,
    private val promote: () -> Unit,
    private val onFailure: (Throwable) -> Unit = {}
) {
    fun promoteIfAllowed(): Boolean {
        if (!permissionGranted()) return false
        return try {
            promote()
            true
        } catch (denied: SecurityException) {
            onFailure(denied)
            false
        } catch (rejected: IllegalStateException) {
            onFailure(rejected)
            false
        }
    }
}
