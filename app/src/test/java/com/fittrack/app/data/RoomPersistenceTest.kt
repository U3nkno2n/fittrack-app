package com.fittrack.app.data

import androidx.test.core.app.ApplicationProvider
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomPersistenceTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val databaseName = "m4_room_persistence.db"
    private val settingsName = "m4_room_persistence.preferences_pb"
    private lateinit var database: AppDatabase
    private lateinit var settingsHolder: TestSettingsStore
    private lateinit var repository: StepRepository

    private val day = LocalDate.of(2026, 11, 22).toEpochDay()

    @Before
    fun setUp() {
        TestEnvironment.deleteDatabase(context, databaseName)
        database = TestEnvironment.database(context, databaseName)
        settingsHolder = TestEnvironment.settings(context, settingsName)
        repository = StepRepository(database, settingsHolder.store)
    }

    @After
    fun tearDown() = runBlocking {
        database.close()
        settingsHolder.release()
        TestEnvironment.deleteDatabase(context, databaseName)
    }

    private fun restartDatabase() {
        database.close()
        database = TestEnvironment.database(context, databaseName)
        repository = StepRepository(database, settingsHolder.store)
    }

    @Test
    fun dailyActivitySurvivesDatabaseReopen() = runBlocking {
        repository.addSteps(day, 1_200)
        repository.setTrackingStatus(day, TrackingStatus.PARTIAL)
        restartDatabase()

        val row = database.dailyActivityDao().getByDay(day)
        assertNotNull(row)
        assertEquals(1_200, row?.steps)
        assertEquals(TrackingStatus.PARTIAL.name, row?.trackingStatus)
    }

    @Test
    fun exerciseCompletionSurvivesDatabaseReopen() = runBlocking {
        repository.setExerciseCompleted(LocalDate.ofEpochDay(day), "Push-ups", true)
        restartDatabase()

        val completion = database.exerciseCompletionDao().getByDay(day)
        assertEquals(1, completion.size)
        assertEquals("Push-ups", completion.first().exerciseId)
        assertEquals(true, completion.first().completed)
    }

    @Test
    fun undoingAnExercisePersistsAsIncomplete() = runBlocking {
        val date = LocalDate.ofEpochDay(day)
        repository.setExerciseCompleted(date, "Push-ups", true)
        repository.setExerciseCompleted(date, "Push-ups", false)
        restartDatabase()

        val completion = database.exerciseCompletionDao().getByDay(day)
        assertEquals(1, completion.size)
        assertEquals(false, completion.first().completed)
    }

    @Test
    fun exerciseCompletionIsSpecificToItsCalendarDate() = runBlocking {
        val date = LocalDate.ofEpochDay(day)
        repository.setExerciseCompleted(date, "Push-ups", true)
        repository.setExerciseCompleted(date.plusDays(1), "Push-ups", false)

        assertEquals(1, database.exerciseCompletionDao().getByDay(day).size)
        assertEquals(true, database.exerciseCompletionDao().getByDay(day).first().completed)
        assertEquals(1, database.exerciseCompletionDao().getByDay(day + 1).size)
        assertEquals(false, database.exerciseCompletionDao().getByDay(day + 1).first().completed)
    }

    @Test
    fun addingStepsTwiceKeepsASingleDailyRecord() = runBlocking {
        repository.addSteps(day, 500)
        repository.addSteps(day, 250)
        val rows = database.dailyActivityDao().observeAll().first()
        assertEquals(1, rows.size)
        assertEquals(750, rows.first().steps)
    }

    @Test
    fun trackingStatusIsPersistedAndPartialIsNotDowngraded() = runBlocking {
        repository.setTrackingStatus(day, TrackingStatus.PARTIAL)
        repository.setTrackingStatus(day, TrackingStatus.OK)
        val row = database.dailyActivityDao().getByDay(day)
        assertEquals(TrackingStatus.PARTIAL.name, row?.trackingStatus)
        restartDatabase()
        assertEquals(
            TrackingStatus.PARTIAL.name,
            database.dailyActivityDao().getByDay(day)?.trackingStatus
        )
    }

    @Test
    fun scheduleIsPersistedForAllSevenDays() = runBlocking {
        repository.saveSetup(8_000, completeSchedule(), LocalDate.of(2026, 11, 22))

        val stored = repository.scheduleFlow.first()
        assertTrue(stored.isComplete)
        assertEquals(DayType.REST, stored.typeFor(3))
        assertEquals(DayType.REST, stored.typeFor(5))
        assertEquals(DayType.EXERCISE, stored.typeFor(1))
        assertEquals(8_000, settingsHolder.store.current().goalSteps)
        assertTrue(settingsHolder.store.current().setupComplete)
    }

    @Test
    fun goalAndScheduleUpdatesArePersisted() = runBlocking {
        val updated = completeSchedule().withType(1, DayType.REST)

        repository.updateGoal(6_000)
        repository.updateSchedule(updated)

        assertEquals(6_000, settingsHolder.store.current().goalSteps)
        assertEquals(updated, repository.scheduleFlow.first())
    }

    @Test
    fun classificationOverrideIsPersistedWithoutChangingSteps() = runBlocking {
        repository.addSteps(day, 4_321)
        repository.setDayTypeOverride(LocalDate.of(2026, 11, 22), DayType.REST)
        restartDatabase()

        val row = database.dailyActivityDao().getByDay(day)
        assertEquals(4_321, row?.steps)
        assertEquals(DayType.REST.name, row?.dayTypeOverride)
        assertEquals(true, row?.classificationEdited)
    }

    @Test
    fun clearingClassificationOverrideRestoresTheDefaultWithoutChangingSteps() = runBlocking {
        repository.addSteps(day, 4_321)
        repository.setDayTypeOverride(LocalDate.of(2026, 11, 22), DayType.REST)
        repository.setDayTypeOverride(LocalDate.of(2026, 11, 22), null)
        restartDatabase()

        val row = database.dailyActivityDao().getByDay(day)
        assertEquals(4_321, row?.steps)
        assertNull(row?.dayTypeOverride)
        assertFalse(row?.classificationEdited ?: true)
    }

    @Test
    fun aDayOverrideIsStoredExactlyAsItWasChosen() = runBlocking {
        val sunday = LocalDate.of(2026, 11, 29)

        repository.setDayTypeOverride(sunday, DayType.EXERCISE)

        val row = database.dailyActivityDao().getByDay(sunday.toEpochDay())
        assertEquals(DayType.EXERCISE.name, row?.dayTypeOverride)
        assertEquals(true, row?.classificationEdited)
    }

    @Test
    fun sensorStateIsRestoredAfterReopen() = runBlocking {
        val state = SensorStateEntity(
            epochId = 1_795_356_749_121L,
            lastRawCounter = 52_199f,
            lastEventMonoNs = 405_319_335_484_240L,
            lastEventWallMs = 1_795_369_855_042L,
            anchorMonoNs = 405_314_376_491_286L,
            anchorWallMs = 1_795_369_850_084L,
            zoneId = "Asia/Calcutta",
            lastSyncAt = 1_795_369_855_052L
        )
        repository.saveSensorState(state)
        restartDatabase()

        val restored = database.sensorStateDao().get()
        assertNotNull(restored)
        assertEquals(52_199f, restored?.lastRawCounter)
        assertEquals("Asia/Calcutta", restored?.zoneId)
        assertEquals(1_795_369_855_052L, restored?.lastSyncAt)
    }

    @Test
    fun recordStepsStoresTheStepTotalAndTheSensorStateTogether() = runBlocking {
        val state = SensorStateEntity(
            epochId = 10L,
            lastRawCounter = 1_000f,
            lastEventMonoNs = 2_000L,
            lastEventWallMs = 3_000L,
            anchorMonoNs = 1_000L,
            anchorWallMs = 2_000L,
            zoneId = "UTC",
            lastSyncAt = 3_000L
        )
        repository.recordSteps(day, 40, state)
        val row = database.dailyActivityDao().getByDay(day)
        val sensor = database.sensorStateDao().get()
        assertEquals(40, row?.steps)
        assertEquals(1_000f, sensor?.lastRawCounter)
    }

    @Test
    fun untrackedDaysBetweenHistoryStartAndFirstTrackingAreNoData() = runBlocking {
        settingsHolder.store.setHistoryStartEpochDayIfAbsent(day - 2)
        repository.markUntrackedHistoryGap(day)
        val rows = database.dailyActivityDao().observeAll().first()
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.trackingStatus == TrackingStatus.NO_DATA.name })
        assertTrue(rows.all { it.steps == 0 })
    }

    @Test
    fun unobservedDaysAreRecordedAsTrackingGapsWithoutLosingRecordedSteps() = runBlocking {
        repository.addSteps(day - 3, 1_234)
        repository.markUnobservedDays(day - 3, day - 1)

        val rows = database.dailyActivityDao().observeAll().first().associateBy { it.dateEpochDay }
        assertEquals(1_234, rows[day - 3]?.steps)
        assertEquals(TrackingStatus.OK.name, rows[day - 3]?.trackingStatus)
        assertEquals(TrackingStatus.NO_DATA.name, rows[day - 2]?.trackingStatus)
        assertEquals(TrackingStatus.NO_DATA.name, rows[day - 1]?.trackingStatus)
        assertEquals(0, rows[day - 2]?.steps)
    }

    @Test
    fun markingTheSameUnobservedRangeTwiceDoesNotDuplicateRows() = runBlocking {
        repository.markUnobservedDays(day - 1, day)
        repository.markUnobservedDays(day - 1, day)

        val rows = database.dailyActivityDao().observeAll().first()
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.trackingStatus == TrackingStatus.NO_DATA.name })
    }

    @Test
    fun anIncompleteScheduleIsRejectedWithoutTouchingStoredRows() = runBlocking {
        repository.saveSetup(
            8_000,
            completeSchedule(),
            LocalDate.of(2026, 11, 22)
        )
        val failure = runCatching {
            repository.saveSetup(
                6_000,
                WeeklySchedule.EMPTY.withType(1, DayType.REST),
                LocalDate.of(2026, 11, 22)
            )
        }.exceptionOrNull()
        assertNotNull(failure)
        assertEquals(8_000, settingsHolder.store.current().goalSteps)
        assertEquals(7, database.weeklyScheduleDao().getAll().size)
    }

    private fun completeSchedule(): WeeklySchedule = WeeklySchedule.EMPTY
        .withType(1, DayType.EXERCISE)
        .withType(2, DayType.EXERCISE)
        .withType(3, DayType.REST)
        .withType(4, DayType.EXERCISE)
        .withType(5, DayType.REST)
        .withType(6, DayType.EXERCISE)
        .withType(7, DayType.EXERCISE)
}
