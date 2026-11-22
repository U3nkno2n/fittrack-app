package com.fittrack.app.tracking

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class TimeBase(val anchorMonoNs: Long, val anchorWallMs: Long) {
    fun wallMsOf(monoNs: Long): Long = anchorWallMs + (monoNs - anchorMonoNs) / 1_000_000L

    fun monoNsOf(wallMs: Long): Long = anchorMonoNs + (wallMs - anchorWallMs) * 1_000_000L

    fun wallMinusMonoMs(): Long = anchorWallMs - anchorMonoNs / 1_000_000L
}

object Attribution {
    fun epochDayOf(wallMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(wallMs).atZone(zone).toLocalDate().toEpochDay()

    fun todayEpochDay(): Long = LocalDate.now().toEpochDay()

    fun currentZoneId(): String = ZoneId.systemDefault().id
}
