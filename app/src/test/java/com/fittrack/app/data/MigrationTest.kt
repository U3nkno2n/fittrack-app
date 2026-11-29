package com.fittrack.app.data

import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import java.io.File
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
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val databaseName = "m4_migration.db"
    private lateinit var databaseFile: File

    @Before
    fun setUp() {
        TestEnvironment.deleteDatabase(context, databaseName)
        databaseFile = context.getDatabasePath(databaseName)
        databaseFile.parentFile?.mkdirs()
    }

    @After
    fun tearDown() {
        TestEnvironment.deleteDatabase(context, databaseName)
    }

    @Test
    fun migratingFromVersion3PreservesHistoryWithoutFabricatingExerciseCompletion() = runBlocking {
        createVersion3Database()

        val database = TestEnvironment.database(context, databaseName)
        val dailyRow = database.dailyActivityDao().getByDay(20_779L)
        assertNotNull(dailyRow)
        assertEquals(3_831, dailyRow?.steps)
        assertEquals("OK", dailyRow?.trackingStatus)
        assertEquals(7, database.weeklyScheduleDao().getAll().size)
        assertNotNull(database.trackingSessionDao().get())
        assertTrue(database.exerciseCompletionDao().getByDay(20_779L).isEmpty())
        database.close()
    }

    @Test
    fun migratingFromVersion2PreservesExistingData() = runBlocking {
        createVersion2Database()

        val database = TestEnvironment.database(context, databaseName)
        val dailyRow = database.dailyActivityDao().getByDay(20_779L)
        assertNotNull(dailyRow)
        assertEquals(3_831, dailyRow?.steps)
        assertEquals("OK", dailyRow?.trackingStatus)
        assertEquals(false, dailyRow?.classificationEdited)
        assertNull(dailyRow?.dayTypeOverride)

        val sensor = database.sensorStateDao().get()
        assertNotNull(sensor)
        assertEquals(52_199f, sensor?.lastRawCounter)
        assertEquals("Asia/Calcutta", sensor?.zoneId)

        val schedule = database.weeklyScheduleDao().getAll()
        assertEquals(7, schedule.size)
        assertTrue(schedule.all { it.dayType == "EXERCISE" })

        assertNull(database.trackingSessionDao().get())
        database.close()
    }

    @Test
    fun migratingFromVersion1PreservesExistingData() = runBlocking {
        createVersion1Database()

        val database = TestEnvironment.database(context, databaseName)
        val dailyRow = database.dailyActivityDao().getByDay(20_779L)
        assertNotNull(dailyRow)
        assertEquals(3_831, dailyRow?.steps)
        assertEquals("OK", dailyRow?.trackingStatus)
        assertEquals(false, dailyRow?.classificationEdited)

        val sensor = database.sensorStateDao().get()
        assertNotNull(sensor)
        assertEquals(52_199f, sensor?.lastRawCounter)

        assertEquals(0, database.weeklyScheduleDao().getAll().size)
        assertNull(database.trackingSessionDao().get())
        database.close()
    }

    @Test
    fun migratingFromVersion4PreservesExistingDataAndAddsThePlanTables() = runBlocking {
        createVersion4Database()

        val database = TestEnvironment.database(context, databaseName)
        val dailyRow = database.dailyActivityDao().getByDay(20_779L)
        assertNotNull(dailyRow)
        assertEquals(3_831, dailyRow?.steps)
        assertEquals("OK", dailyRow?.trackingStatus)

        val completion = database.exerciseCompletionDao().getByDay(20_779L)
        assertEquals(1, completion.size)
        assertEquals("Push-ups", completion.first().exerciseId)
        assertEquals(true, completion.first().completed)

        assertEquals(7, database.weeklyScheduleDao().getAll().size)
        assertNotNull(database.trackingSessionDao().get())

        assertTrue(database.workoutPlanDao().activeVersions().isEmpty())
        assertTrue(database.pendingWorkoutSubmissionDao().get("missing") == null)
        assertNull(database.workoutSnapshotDao().get(20_779L))
        database.close()
    }

    private fun createVersion4Database() {
        val db = SQLiteDatabase.openOrCreateDatabase(databaseFile, null)
        db.version = 4
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_activity` (`dateEpochDay` INTEGER NOT NULL, " +
                "`steps` INTEGER NOT NULL, `trackingStatus` TEXT NOT NULL, `attribution` TEXT, " +
                "`classificationEdited` INTEGER NOT NULL DEFAULT 0, `dayTypeOverride` TEXT, " +
                "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`dateEpochDay`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `exercise_completion` (`dateEpochDay` INTEGER NOT NULL, " +
                "`exerciseId` TEXT NOT NULL, `completed` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`dateEpochDay`, `exerciseId`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sensor_state` (`id` INTEGER NOT NULL, `epochId` INTEGER NOT NULL, " +
                "`lastRawCounter` REAL NOT NULL, `lastEventMonoNs` INTEGER NOT NULL, " +
                "`lastEventWallMs` INTEGER NOT NULL, `anchorMonoNs` INTEGER NOT NULL, " +
                "`anchorWallMs` INTEGER NOT NULL, `zoneId` TEXT NOT NULL, `lastSyncAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `weekly_schedule` (`dayOfWeek` INTEGER NOT NULL, " +
                "`dayType` TEXT NOT NULL, PRIMARY KEY(`dayOfWeek`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `tracking_session` (`id` INTEGER NOT NULL, `active` INTEGER NOT NULL, " +
                "`startedAt` INTEGER NOT NULL, `endedAt` INTEGER, PRIMARY KEY(`id`))"
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '1f957b4abbde80335acf894b961fd9d1')"
        )
        db.execSQL(
            "INSERT INTO daily_activity VALUES (20779, 3831, 'OK', NULL, 0, NULL, 1795370858851)"
        )
        db.execSQL(
            "INSERT INTO exercise_completion VALUES (20779, 'Push-ups', 1, 1795370858851)"
        )
        db.execSQL(
            "INSERT INTO sensor_state VALUES (1, 1795356749121, 52199.0, 405319335484240, " +
                "1795369855042, 405314376491286, 1795369850084, 'Asia/Calcutta', 1795369855052)"
        )
        (1..7).forEach { day ->
            db.execSQL("INSERT INTO weekly_schedule VALUES ($day, 'EXERCISE')")
        }
        db.execSQL("INSERT INTO tracking_session VALUES (1, 0, 1795369855052, NULL)")
        db.close()
    }

    private fun createVersion3Database() {
        val db = SQLiteDatabase.openOrCreateDatabase(databaseFile, null)
        db.version = 3
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_activity` (`dateEpochDay` INTEGER NOT NULL, " +
                "`steps` INTEGER NOT NULL, `trackingStatus` TEXT NOT NULL, `attribution` TEXT, " +
                "`classificationEdited` INTEGER NOT NULL DEFAULT 0, `dayTypeOverride` TEXT, " +
                "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`dateEpochDay`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sensor_state` (`id` INTEGER NOT NULL, `epochId` INTEGER NOT NULL, " +
                "`lastRawCounter` REAL NOT NULL, `lastEventMonoNs` INTEGER NOT NULL, " +
                "`lastEventWallMs` INTEGER NOT NULL, `anchorMonoNs` INTEGER NOT NULL, " +
                "`anchorWallMs` INTEGER NOT NULL, `zoneId` TEXT NOT NULL, `lastSyncAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `weekly_schedule` (`dayOfWeek` INTEGER NOT NULL, " +
                "`dayType` TEXT NOT NULL, PRIMARY KEY(`dayOfWeek`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `tracking_session` (`id` INTEGER NOT NULL, `active` INTEGER NOT NULL, " +
                "`startedAt` INTEGER NOT NULL, `endedAt` INTEGER, PRIMARY KEY(`id`))"
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '544bc82febe7bea4f0d0162174c41ee1')"
        )
        db.execSQL(
            "INSERT INTO daily_activity VALUES (20779, 3831, 'OK', NULL, 0, NULL, 1795370858851)"
        )
        db.execSQL(
            "INSERT INTO sensor_state VALUES (1, 1795356749121, 52199.0, 405319335484240, " +
                "1795369855042, 405314376491286, 1795369850084, 'Asia/Calcutta', 1795369855052)"
        )
        (1..7).forEach { day ->
            db.execSQL("INSERT INTO weekly_schedule VALUES ($day, 'EXERCISE')")
        }
        db.execSQL("INSERT INTO tracking_session VALUES (1, 0, 1795369855052, NULL)")
        db.close()
    }

    private fun createVersion2Database() {
        val db = SQLiteDatabase.openOrCreateDatabase(databaseFile, null)
        db.version = 2
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_activity` (`dateEpochDay` INTEGER NOT NULL, " +
                "`steps` INTEGER NOT NULL, `trackingStatus` TEXT NOT NULL, `attribution` TEXT, " +
                "`classificationEdited` INTEGER NOT NULL DEFAULT 0, `dayTypeOverride` TEXT, " +
                "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`dateEpochDay`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sensor_state` (`id` INTEGER NOT NULL, `epochId` INTEGER NOT NULL, " +
                "`lastRawCounter` REAL NOT NULL, `lastEventMonoNs` INTEGER NOT NULL, " +
                "`lastEventWallMs` INTEGER NOT NULL, `anchorMonoNs` INTEGER NOT NULL, " +
                "`anchorWallMs` INTEGER NOT NULL, `zoneId` TEXT NOT NULL, `lastSyncAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `weekly_schedule` (`dayOfWeek` INTEGER NOT NULL, " +
                "`dayType` TEXT NOT NULL, PRIMARY KEY(`dayOfWeek`))"
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '3b8af9d19d73281500161634bc1329dc')"
        )
        db.execSQL(
            "INSERT INTO daily_activity VALUES (20779, 3831, 'OK', NULL, 0, NULL, 1795370858851)"
        )
        db.execSQL(
            "INSERT INTO sensor_state VALUES (1, 1795356749121, 52199.0, 405319335484240, " +
                "1795369855042, 405314376491286, 1795369850084, 'Asia/Calcutta', 1795369855052)"
        )
        (1..7).forEach { day ->
            db.execSQL("INSERT INTO weekly_schedule VALUES ($day, 'EXERCISE')")
        }
        db.close()
    }

    private fun createVersion1Database() {
        val db = SQLiteDatabase.openOrCreateDatabase(databaseFile, null)
        db.version = 1
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_activity` (`dateEpochDay` INTEGER NOT NULL, " +
                "`steps` INTEGER NOT NULL, `trackingStatus` TEXT NOT NULL, `attribution` TEXT, " +
                "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`dateEpochDay`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sensor_state` (`id` INTEGER NOT NULL, `epochId` INTEGER NOT NULL, " +
                "`lastRawCounter` REAL NOT NULL, `lastEventMonoNs` INTEGER NOT NULL, " +
                "`lastEventWallMs` INTEGER NOT NULL, `anchorMonoNs` INTEGER NOT NULL, " +
                "`anchorWallMs` INTEGER NOT NULL, `zoneId` TEXT NOT NULL, `lastSyncAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))"
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                "VALUES(42, '1459fdda38a5cda2dd83ceaea0eba496')"
        )
        db.execSQL("INSERT INTO daily_activity VALUES (20779, 3831, 'OK', NULL, 1795370858851)")
        db.execSQL(
            "INSERT INTO sensor_state VALUES (1, 1795356749121, 52199.0, 405319335484240, " +
                "1795369855042, 405314376491286, 1795369850084, 'Asia/Calcutta', 1795369855052)"
        )
        db.close()
    }
}
