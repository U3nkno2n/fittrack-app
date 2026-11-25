package com.fittrack.app.data

import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.ExerciseCompletion
import com.fittrack.app.domain.TrackingStatus
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SensorStateMappingTest {
    private val entity = SensorStateEntity(
        id = 1,
        epochId = 1_795_356_749_121L,
        lastRawCounter = 52_199f,
        lastEventMonoNs = 405_319_335_484_240L,
        lastEventWallMs = 1_795_369_855_042L,
        anchorMonoNs = 405_314_376_491_286L,
        anchorWallMs = 1_795_369_850_084L,
        zoneId = "Asia/Calcutta",
        lastSyncAt = 1_795_369_855_052L
    )

    @Test
    fun anEntityMapsToASnapshotWithEveryField() {
        val snapshot = entity.toSnapshot()
        assertEquals(entity.epochId, snapshot.epochId)
        assertEquals(entity.lastRawCounter, snapshot.lastRawCounter, 0.0001f)
        assertEquals(entity.lastEventMonoNs, snapshot.lastEventMonoNs)
        assertEquals(entity.lastEventWallMs, snapshot.lastEventWallMs)
        assertEquals(entity.anchorMonoNs, snapshot.anchorMonoNs)
        assertEquals(entity.anchorWallMs, snapshot.anchorWallMs)
        assertEquals(entity.zoneId, snapshot.zoneId)
        assertEquals(entity.lastSyncAt, snapshot.lastSyncAt)
    }

    @Test
    fun aSnapshotMapsBackToTheSameEntity() {
        assertEquals(entity, entity.toSnapshot().toEntity())
    }

    @Test
    fun aStoredSnapshotAlwaysUsesTheSingleSensorRow() {
        val snapshot = entity.toSnapshot()
        assertEquals(1, snapshot.toEntity().id)
    }

    @Test
    fun aDailyRowMapsToADayRecord() {
        val date = LocalDate.of(2026, 11, 22)
        val record = DailyActivityEntity(
            dateEpochDay = date.toEpochDay(),
            steps = 3_831,
            trackingStatus = "PARTIAL"
        ).toDayRecord()
        assertEquals(date, record.date)
        assertEquals(3_831, record.steps)
        assertEquals(TrackingStatus.PARTIAL, record.trackingStatus)
        assertNull(record.dayTypeOverride)
    }

    @Test
    fun aStoredDayTypeOverrideIsMappedToTheDomainType() {
        val date = LocalDate.of(2026, 11, 22)
        val record = DailyActivityEntity(
            dateEpochDay = date.toEpochDay(),
            steps = 100,
            trackingStatus = "OK",
            classificationEdited = true,
            dayTypeOverride = DayType.REST.name
        ).toDayRecord()
        assertEquals(DayType.REST, record.dayTypeOverride)
    }

    @Test
    fun exerciseCompletionRowsAreMappedWithoutLosingUndoState() {
        val completion = listOf(
            ExerciseCompletionEntity(
                dateEpochDay = 20_779L,
                exerciseId = "Push-ups",
                completed = true
            ),
            ExerciseCompletionEntity(
                dateEpochDay = 20_779L,
                exerciseId = "Plank",
                completed = false
            )
        ).toExerciseCompletion()

        assertEquals(true, completion.states["Push-ups"])
        assertEquals(false, completion.states["Plank"])
        assertFalse(completion.isEmpty)
    }

    @Test
    fun everyStoredTrackingStatusIsMappedToTheDomainType() {
        val date = LocalDate.of(2026, 11, 22).toEpochDay()
        TrackingStatus.entries.forEach { status ->
            val record = DailyActivityEntity(
                dateEpochDay = date,
                steps = 0,
                trackingStatus = status.name
            ).toDayRecord()
            assertEquals(status, record.trackingStatus)
        }
    }
}
