package com.fittrack.app.data

import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import java.io.File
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

    @Test
    fun migratingFromVersion5RemovesTheDuplicatePendingSubmissionsAndKeepsTheRest() = runBlocking {
        createVersion5Database()

        val database = TestEnvironment.database(context, databaseName)
        val dao = database.pendingWorkoutSubmissionDao()

        val pending = dao.observePending().first()
        assertEquals(2, pending.size)
        assertEquals(setOf("s2", "s3"), pending.map { it.submissionId }.toSet())
        assertTrue(pending.all { it.pendingHash == it.contentHash })

        val dailyRow = database.dailyActivityDao().getByDay(20_779L)
        assertEquals(3_831, dailyRow?.steps)
        database.close()
    }

    /**
     * A database of schema version 5.
     *
     * It holds two waiting submissions with the same content, so the migration to version 6 has
     * to remove the older duplicate and has to give every waiting submission its content hash.
     */
    private fun createVersion5Database() {
        val db = SQLiteDatabase.openOrCreateDatabase(databaseFile, null)
        db.version = 5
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
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workout_plan` (`planId` TEXT NOT NULL, `origin` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`planId`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workout_plan_version` (`versionId` TEXT NOT NULL, `planId` TEXT NOT NULL, " +
                "`versionNumber` INTEGER NOT NULL, `name` TEXT NOT NULL, `description` TEXT, " +
                "`durationWeeks` INTEGER NOT NULL, `effectiveStartEpochDay` INTEGER NOT NULL, " +
                "`effectiveEndEpochDay` INTEGER, `status` TEXT NOT NULL, `source` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`versionId`), " +
                "FOREIGN KEY(`planId`) REFERENCES `workout_plan`(`planId`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_workout_plan_version_planId` " +
                "ON `workout_plan_version` (`planId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_workout_plan_version_effectiveStartEpochDay` " +
                "ON `workout_plan_version` (`effectiveStartEpochDay`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workout_plan_day` (`dayId` TEXT NOT NULL, `versionId` TEXT NOT NULL, " +
                "`dayOfWeek` INTEGER NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, " +
                "`position` INTEGER NOT NULL, PRIMARY KEY(`dayId`), " +
                "FOREIGN KEY(`versionId`) REFERENCES `workout_plan_version`(`versionId`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_workout_plan_day_versionId` ON `workout_plan_day` (`versionId`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workout_plan_exercise` (`dayId` TEXT NOT NULL, " +
                "`exerciseId` TEXT NOT NULL, `versionId` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "`description` TEXT, `sets` INTEGER, `repetitions` INTEGER, `durationSeconds` INTEGER, " +
                "`restSeconds` INTEGER, `position` INTEGER NOT NULL, PRIMARY KEY(`dayId`, `exerciseId`), " +
                "FOREIGN KEY(`dayId`) REFERENCES `workout_plan_day`(`dayId`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_workout_plan_exercise_dayId` " +
                "ON `workout_plan_exercise` (`dayId`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workout_plan_progression` (`progressionId` TEXT NOT NULL, " +
                "`dayId` TEXT NOT NULL, `exerciseId` TEXT NOT NULL, `versionId` TEXT NOT NULL, " +
                "`fromWeek` INTEGER NOT NULL, `toWeek` INTEGER NOT NULL, `sets` INTEGER, " +
                "`repetitions` INTEGER, `durationSeconds` INTEGER, PRIMARY KEY(`progressionId`), " +
                "FOREIGN KEY(`dayId`, `exerciseId`) REFERENCES `workout_plan_exercise`(`dayId`, `exerciseId`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_workout_plan_progression_dayId_exerciseId` " +
                "ON `workout_plan_progression` (`dayId`, `exerciseId`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `pending_workout_submission` (`submissionId` TEXT NOT NULL, " +
                "`planName` TEXT NOT NULL, `description` TEXT, `durationWeeks` INTEGER NOT NULL, " +
                "`source` TEXT NOT NULL, `sourceName` TEXT, `submittedAt` INTEGER NOT NULL, " +
                "`status` TEXT NOT NULL, `validationError` TEXT, `payloadJson` TEXT, " +
                "`contentHash` TEXT NOT NULL, PRIMARY KEY(`submissionId`))"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_pending_workout_submission_status` " +
                "ON `pending_workout_submission` (`status`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workout_snapshot` (`dateEpochDay` INTEGER NOT NULL, " +
                "`versionId` TEXT, `planId` TEXT, `dayType` TEXT NOT NULL, `dayName` TEXT NOT NULL, " +
                "`programmeWeek` INTEGER, `capturedAt` INTEGER NOT NULL, PRIMARY KEY(`dateEpochDay`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `workout_snapshot_exercise` (`dateEpochDay` INTEGER NOT NULL, " +
                "`exerciseId` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT, `sets` INTEGER, " +
                "`repetitions` INTEGER, `durationSeconds` INTEGER, `restSeconds` INTEGER, " +
                "`position` INTEGER NOT NULL, PRIMARY KEY(`dateEpochDay`, `exerciseId`), " +
                "FOREIGN KEY(`dateEpochDay`) REFERENCES `workout_snapshot`(`dateEpochDay`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_workout_snapshot_exercise_dateEpochDay` " +
                "ON `workout_snapshot_exercise` (`dateEpochDay`)"
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        db.execSQL(
            "INSERT OR REPLACE INTO room_master_table (id, identity_hash) " +
                "VALUES(42, 'cdf3656bdc57ed729ffe4b91b027acbc')"
        )
        db.execSQL(
            "INSERT INTO daily_activity VALUES (20779, 3831, 'OK', NULL, 0, NULL, 1795370858851)"
        )
        db.execSQL(
            "INSERT INTO pending_workout_submission VALUES " +
                "('s1', 'Plan', NULL, 4, 'SHARE', 'plan.json', 1, 'PENDING_VALID', NULL, NULL, 'hash-a')"
        )
        db.execSQL(
            "INSERT INTO pending_workout_submission VALUES " +
                "('s2', 'Plan', NULL, 4, 'SHARE', 'plan.json', 2, 'PENDING_VALID', NULL, NULL, 'hash-a')"
        )
        db.execSQL(
            "INSERT INTO pending_workout_submission VALUES " +
                "('s3', 'Other plan', NULL, 4, 'FILE_PICKER', 'other.json', 3, 'PENDING_VALID', NULL, NULL, 'hash-b')"
        )
        db.close()
    }

    private fun createVersion4Database() {        val db = SQLiteDatabase.openOrCreateDatabase(databaseFile, null)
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
