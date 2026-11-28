package com.fittrack.app.tracking

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Stops a service that cannot keep tracking and records why tracking is unavailable.
 *
 * The service is stopped before the bookkeeping runs because a service that was started with
 * `startForegroundService()` has to post its notification within five seconds, otherwise the
 * platform kills the application. The bookkeeping therefore continues on a scope that outlives
 * the service.
 */
class TrackingShutdown(
    private val stopService: () -> Unit,
    private val persist: suspend () -> Unit,
    private val onError: (Throwable) -> Unit = {}
) {
    fun run(scope: CoroutineScope) {
        stopService()
        scope.launch {
            try {
                persist()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                onError(error)
            }
        }
    }
}
