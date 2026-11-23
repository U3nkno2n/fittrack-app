package com.fittrack.app.tracking

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fittrack.app.data.SensorStateEntity
import com.fittrack.app.data.StepRepository
import com.fittrack.app.data.TestEnvironment
import com.fittrack.app.data.toSnapshot
import com.fittrack.app.domain.TrackingStatus
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrackingRestartTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseName = "m4_tracking_restart.db"
    private val settingsName = "m4_tracking_restart.preferences_pb"
    private lateinit var database: com.fittrack.app.data.AppDatabase
    private lateinit var repository: StepRepository
    private val today = LocalDate.now().toEpochDay()

    @Before
    fun setUp() {
        TestEnvironment.deleteDatabase(context, databaseName)
        database = TestEnvironment.database(context, databaseName)
        repository = StepRepository(database, TestEnvironment.settings(context, settingsName).store)
    }

    @After
    fun tearDown() {
        database.close()
        TestEnvironment.deleteDatabase(context, databaseName)
    }

    private fun restart() {
        database.close()
        database = TestEnvironment.database(context, databaseName)
        repository = StepRepository(database, TestEnvironment.settings(context, settingsName, reset = false).store)
    }

    @Test
    fun theSameEventIsNotCountedTwiceAfterARestart() = runBlocking {
        repository.saveSensorState(sensorState(counter = 100f, wallMs = System.currentTimeMillis()))
        repository.addSteps(today, 500)
        restart()

        val previous = repository.loadSensorState()?.toSnapshot()
        val decision = StepAccumulator.decide(
            previous = previous,
            counter = 100f,
            eventTimeNs = previous!!.lastEventMonoNs + 1_000_000_000L,
            wallMs = previous.lastEventWallMs + 1_000L
        )
        assertEquals(StepDecision.Ignore, decision)
        assertEquals(500, repository.dailyRowsFlow.first().first().steps)
    }

    @Test
    fun stepsRecordedBeforeARestartAreNotCountedAgain() = runBlocking {
        val baselineWallMs = System.currentTimeMillis()
        repository.saveSensorState(sensorState(counter = 100f, wallMs = baselineWallMs))
        repository.addSteps(today, 500)
        restart()

        val previous = repository.loadSensorState()?.toSnapshot()
        val eventTimeNs = previous!!.lastEventMonoNs + 1_000_000_000L
        val wallMs = previous.lastEventWallMs + 1_000L
        val decision = StepAccumulator.decide(previous, 130f, eventTimeNs, wallMs)
        assertTrue(decision is StepDecision.Count)
        val count = decision as StepDecision.Count
        assertEquals(30, count.delta)

        repository.recordSteps(
            count.day,
            count.delta,
            sensorState(counter = 130f, wallMs = wallMs, monoNs = eventTimeNs)
        )
        restart()

        val restored = repository.loadSensorState()?.toSnapshot()
        val replay = StepAccumulator.decide(
            previous = restored,
            counter = 130f,
            eventTimeNs = restored!!.lastEventMonoNs + 1_000_000_000L,
            wallMs = restored.lastEventWallMs + 1_000L
        )
        assertEquals(StepDecision.Ignore, replay)
        assertEquals(530, repository.dailyRowsFlow.first().first().steps)
        assertEquals(130f, repository.loadSensorState()?.lastRawCounter)
    }

    @Test
    fun anUncleanSessionEndMarksTheUnobservedDayPartial() = runBlocking {
        val lastContact = System.currentTimeMillis() - 10 * 60_000L
        repository.saveSensorState(sensorState(counter = 100f, wallMs = lastContact))
        repository.beginTrackingSession(lastContact)
        restart()

        val reconciled = repository.reconcileTrackingSession(System.currentTimeMillis())
        assertEquals(1, reconciled.size)
        val row = repository.dailyRowsFlow.first().first { it.dateEpochDay == today }
        assertEquals(TrackingStatus.PARTIAL.name, row.trackingStatus)
    }

    @Test
    fun untouchedDaysBetweenAnUncleanSessionEndAreNoData() = runBlocking {
        val lastContact = System.currentTimeMillis() - 2 * 24 * 60 * 60_000L
        repository.saveSensorState(sensorState(counter = 100f, wallMs = lastContact))
        repository.beginTrackingSession(lastContact)
        restart()

        repository.reconcileTrackingSession(System.currentTimeMillis())
        val rows = repository.dailyRowsFlow.first().associateBy { it.dateEpochDay }
        assertEquals(TrackingStatus.PARTIAL.name, rows[today - 2]?.trackingStatus)
        assertEquals(TrackingStatus.NO_DATA.name, rows[today - 1]?.trackingStatus)
        assertEquals(TrackingStatus.PARTIAL.name, rows[today]?.trackingStatus)
    }

    @Test
    fun aCleanlyEndedSessionDoesNotMarkAnInterruption() = runBlocking {
        val lastContact = System.currentTimeMillis() - 10 * 60_000L
        repository.saveSensorState(sensorState(counter = 100f, wallMs = lastContact))
        repository.beginTrackingSession(lastContact)
        repository.endTrackingSession(lastContact)
        restart()

        val reconciled = repository.reconcileTrackingSession(System.currentTimeMillis())
        assertTrue(reconciled.isEmpty())
        assertTrue(repository.dailyRowsFlow.first().isEmpty())
    }

    @Test
    fun aFreshInstallHasNoInterruptionToRecord() = runBlocking {
        val reconciled = repository.reconcileTrackingSession(System.currentTimeMillis())
        assertTrue(reconciled.isEmpty())
        assertTrue(repository.dailyRowsFlow.first().isEmpty())
    }

    private fun sensorState(counter: Float, wallMs: Long, monoNs: Long = 1_000_000_000L) =
        SensorStateEntity(
            epochId = 1L,
            lastRawCounter = counter,
            lastEventMonoNs = monoNs,
            lastEventWallMs = wallMs,
            anchorMonoNs = monoNs,
            anchorWallMs = wallMs,
            zoneId = ZoneId.systemDefault().id,
            lastSyncAt = wallMs
        )
}
