package com.fittrack.app.domain

enum class TrackingStatus {
    OK,
    PARTIAL,
    NO_DATA;

    companion object {
        fun merge(existing: TrackingStatus?, incoming: TrackingStatus): TrackingStatus = when {
            existing == null -> incoming
            existing == incoming -> incoming
            incoming == OK -> if (existing == PARTIAL) PARTIAL else OK
            incoming == PARTIAL -> PARTIAL
            else -> if (existing == PARTIAL) PARTIAL else NO_DATA
        }
    }
}
