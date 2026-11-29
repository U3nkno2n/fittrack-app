package com.fittrack.app.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "daily_activity")
data class DailyActivityEntity(
    @PrimaryKey val dateEpochDay: Long,
    val steps: Int = 0,
    val trackingStatus: String = "OK",
    val attribution: String? = null,
    @ColumnInfo(defaultValue = "0") val classificationEdited: Boolean = false,
    val dayTypeOverride: String? = null,
    val updatedAt: Long = 0L
)

@Entity(
    tableName = "exercise_completion",
    primaryKeys = ["dateEpochDay", "exerciseId"]
)
data class ExerciseCompletionEntity(
    val dateEpochDay: Long,
    val exerciseId: String,
    val completed: Boolean,
    val updatedAt: Long = 0L
)

@Entity(tableName = "sensor_state")
data class SensorStateEntity(
    @PrimaryKey val id: Int = 1,
    val epochId: Long,
    val lastRawCounter: Float,
    val lastEventMonoNs: Long,
    val lastEventWallMs: Long,
    val anchorMonoNs: Long,
    val anchorWallMs: Long,
    val zoneId: String,
    val lastSyncAt: Long
)

@Entity(tableName = "weekly_schedule")
data class WeeklyScheduleEntity(
    @PrimaryKey val dayOfWeek: Int,
    val dayType: String
)

@Entity(tableName = "tracking_session")
data class TrackingSessionEntity(
    @PrimaryKey val id: Int = 1,
    val active: Boolean = false,
    val startedAt: Long = 0L,
    val endedAt: Long? = null
)

@Dao
interface DailyActivityDao {
    @Upsert
    suspend fun upsert(row: DailyActivityEntity)

    @Query("SELECT * FROM daily_activity WHERE dateEpochDay = :day")
    suspend fun getByDay(day: Long): DailyActivityEntity?

    @Query("SELECT * FROM daily_activity ORDER BY dateEpochDay DESC")
    fun observeAll(): Flow<List<DailyActivityEntity>>

    @Query("SELECT * FROM daily_activity WHERE dateEpochDay BETWEEN :from AND :to")
    suspend fun getRange(from: Long, to: Long): List<DailyActivityEntity>
}

@Dao
interface ExerciseCompletionDao {
    @Upsert
    suspend fun upsert(row: ExerciseCompletionEntity)

    @Query("SELECT * FROM exercise_completion WHERE dateEpochDay = :day")
    suspend fun getByDay(day: Long): List<ExerciseCompletionEntity>

    @Query("SELECT * FROM exercise_completion WHERE dateEpochDay BETWEEN :from AND :to")
    suspend fun getRange(from: Long, to: Long): List<ExerciseCompletionEntity>

    @Query("DELETE FROM exercise_completion WHERE dateEpochDay = :day AND exerciseId = :exerciseId")
    suspend fun delete(day: Long, exerciseId: String)

    @Query("SELECT * FROM exercise_completion ORDER BY dateEpochDay")
    fun observeAll(): Flow<List<ExerciseCompletionEntity>>
}

@Dao
interface SensorStateDao {
    @Upsert
    suspend fun upsert(row: SensorStateEntity)

    @Query("SELECT * FROM sensor_state WHERE id = 1")
    suspend fun get(): SensorStateEntity?
}

@Dao
interface WeeklyScheduleDao {
    @Upsert
    suspend fun upsert(row: WeeklyScheduleEntity)

    @Query("SELECT * FROM weekly_schedule")
    fun observeAll(): Flow<List<WeeklyScheduleEntity>>

    @Query("SELECT * FROM weekly_schedule")
    suspend fun getAll(): List<WeeklyScheduleEntity>
}

@Dao
interface TrackingSessionDao {
    @Upsert
    suspend fun upsert(row: TrackingSessionEntity)

    @Query("SELECT * FROM tracking_session WHERE id = 1")
    suspend fun get(): TrackingSessionEntity?
}
