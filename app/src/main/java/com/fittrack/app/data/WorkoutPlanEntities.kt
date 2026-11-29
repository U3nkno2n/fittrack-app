package com.fittrack.app.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * The identity of a workout plan. A plan groups the versions that belong together, so a plan that
 * is edited keeps its programme week and its history.
 */
@Entity(tableName = "workout_plan")
data class WorkoutPlanEntity(
    @PrimaryKey val planId: String,
    val origin: String,
    val createdAt: Long
)

/**
 * One immutable version of a workout plan.
 *
 * A version is effective from [effectiveStartEpochDay] until [effectiveEndEpochDay]. The end is
 * exclusive of the next version's start, so two versions can never cover the same day.
 */
@Entity(
    tableName = "workout_plan_version",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutPlanEntity::class,
            parentColumns = ["planId"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["planId"]), Index(value = ["effectiveStartEpochDay"])]
)
data class WorkoutPlanVersionEntity(
    @PrimaryKey val versionId: String,
    val planId: String,
    val versionNumber: Int,
    val name: String,
    val description: String?,
    val durationWeeks: Int,
    val effectiveStartEpochDay: Long,
    val effectiveEndEpochDay: Long?,
    val status: String,
    val source: String,
    val createdAt: Long
)

/** One weekday of a plan version. */
@Entity(
    tableName = "workout_plan_day",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutPlanVersionEntity::class,
            parentColumns = ["versionId"],
            childColumns = ["versionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["versionId"])]
)
data class WorkoutPlanDayEntity(
    @PrimaryKey val dayId: String,
    val versionId: String,
    val dayOfWeek: Int,
    val name: String,
    val type: String,
    val position: Int
)

/**
 * One exercise of a plan day.
 *
 * The identifier is unique inside a day. The same exercise may be planned on several weekdays,
 * every day keeps its own target and its own progression.
 */
@Entity(
    tableName = "workout_plan_exercise",
    primaryKeys = ["dayId", "exerciseId"],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutPlanDayEntity::class,
            parentColumns = ["dayId"],
            childColumns = ["dayId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["dayId"])]
)
data class WorkoutPlanExerciseEntity(
    val dayId: String,
    val exerciseId: String,
    val versionId: String,
    val name: String,
    val description: String?,
    val sets: Int?,
    val repetitions: Int?,
    val durationSeconds: Int?,
    val restSeconds: Int?,
    val position: Int
)

/** One progression step of an exercise: the target that applies from [fromWeek] to [toWeek]. */
@Entity(
    tableName = "workout_plan_progression",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutPlanExerciseEntity::class,
            parentColumns = ["dayId", "exerciseId"],
            childColumns = ["dayId", "exerciseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["dayId", "exerciseId"])]
)
data class WorkoutPlanProgressionEntity(
    @PrimaryKey val progressionId: String,
    val dayId: String,
    val exerciseId: String,
    val versionId: String,
    val fromWeek: Int,
    val toWeek: Int,
    val sets: Int?,
    val repetitions: Int?,
    val durationSeconds: Int?
)

/**
 * A plan that was received but is not active yet.
 *
 * A submission never changes the active plan. It stays pending until the user reviews it and
 * approves it with an effective date.
 *
 * The [pendingHash] holds the content hash of a waiting submission. It is unique, so the same
 * document can never be stored twice while it waits, and it is cleared when the submission is
 * approved, rejected or dismissed.
 */
@Entity(
    tableName = "pending_workout_submission",
    indices = [
        Index(value = ["status"]),
        Index(value = ["pendingHash"], unique = true)
    ]
)
data class PendingWorkoutSubmissionEntity(
    @PrimaryKey val submissionId: String,
    val planName: String,
    val description: String?,
    val durationWeeks: Int,
    val source: String,
    val sourceName: String?,
    val submittedAt: Long,
    val status: String,
    val validationError: String?,
    val payloadJson: String?,
    val contentHash: String,
    val pendingHash: String? = null
)

/**
 * The workout that was prescribed on one past date.
 *
 * A snapshot is written once and never rewritten, so a later plan change can never alter what a
 * historical day shows.
 */
@Entity(tableName = "workout_snapshot")
data class WorkoutSnapshotEntity(
    @PrimaryKey val dateEpochDay: Long,
    val versionId: String?,
    val planId: String?,
    val dayType: String,
    val dayName: String,
    val programmeWeek: Int?,
    val capturedAt: Long
)

/** One prescribed exercise of a historical workout. */
@Entity(
    tableName = "workout_snapshot_exercise",
    primaryKeys = ["dateEpochDay", "exerciseId"],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSnapshotEntity::class,
            parentColumns = ["dateEpochDay"],
            childColumns = ["dateEpochDay"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["dateEpochDay"])]
)
data class WorkoutSnapshotExerciseEntity(
    val dateEpochDay: Long,
    val exerciseId: String,
    val name: String,
    val description: String?,
    val sets: Int?,
    val repetitions: Int?,
    val durationSeconds: Int?,
    val restSeconds: Int?,
    val position: Int
)

@Dao
interface WorkoutPlanDao {
    @Query("SELECT * FROM workout_plan ORDER BY createdAt")
    fun observePlans(): Flow<List<WorkoutPlanEntity>>

    @Query("SELECT * FROM workout_plan_version WHERE status = 'ACTIVE' ORDER BY effectiveStartEpochDay, versionNumber")
    fun observeVersions(): Flow<List<WorkoutPlanVersionEntity>>

    @Query("SELECT * FROM workout_plan_day ORDER BY versionId, dayOfWeek")
    fun observeDays(): Flow<List<WorkoutPlanDayEntity>>

    @Query("SELECT * FROM workout_plan_exercise ORDER BY dayId, position")
    fun observeExercises(): Flow<List<WorkoutPlanExerciseEntity>>

    @Query("SELECT * FROM workout_plan_progression ORDER BY dayId, exerciseId, fromWeek")
    fun observeProgression(): Flow<List<WorkoutPlanProgressionEntity>>

    @Upsert
    suspend fun upsertPlan(row: WorkoutPlanEntity)

    @Upsert
    suspend fun upsertVersion(row: WorkoutPlanVersionEntity)

    @Upsert
    suspend fun upsertDay(row: WorkoutPlanDayEntity)

    @Upsert
    suspend fun upsertExercise(row: WorkoutPlanExerciseEntity)

    @Upsert
    suspend fun upsertProgression(row: WorkoutPlanProgressionEntity)

    @Query("SELECT * FROM workout_plan WHERE planId = :planId")
    suspend fun plan(planId: String): WorkoutPlanEntity?

    @Query("SELECT * FROM workout_plan_version WHERE versionId = :versionId")
    suspend fun version(versionId: String): WorkoutPlanVersionEntity?

    @Query("SELECT * FROM workout_plan_version WHERE status = 'ACTIVE' ORDER BY effectiveStartEpochDay, versionNumber")
    suspend fun activeVersions(): List<WorkoutPlanVersionEntity>

    @Query("SELECT * FROM workout_plan_version WHERE planId = :planId ORDER BY versionNumber")
    suspend fun versionsOfPlan(planId: String): List<WorkoutPlanVersionEntity>

    @Query("SELECT * FROM workout_plan_day")
    suspend fun days(): List<WorkoutPlanDayEntity>

    @Query("SELECT * FROM workout_plan_exercise")
    suspend fun exercises(): List<WorkoutPlanExerciseEntity>

    @Query("SELECT * FROM workout_plan_progression")
    suspend fun progression(): List<WorkoutPlanProgressionEntity>

    @Query("UPDATE workout_plan_version SET effectiveEndEpochDay = :endEpochDay WHERE versionId = :versionId")
    suspend fun setVersionEnd(versionId: String, endEpochDay: Long)

    @Query("UPDATE workout_plan_version SET status = 'SUPERSEDED' WHERE versionId = :versionId")
    suspend fun supersedeVersion(versionId: String)
}

@Dao
interface PendingWorkoutSubmissionDao {
    @Query(
        "SELECT * FROM pending_workout_submission " +
            "WHERE status IN ('PENDING_VALID', 'PENDING_INVALID') ORDER BY submittedAt DESC"
    )
    fun observePending(): Flow<List<PendingWorkoutSubmissionEntity>>

    @Query("SELECT * FROM pending_workout_submission WHERE submissionId = :submissionId")
    suspend fun get(submissionId: String): PendingWorkoutSubmissionEntity?

    @Query(
        "SELECT * FROM pending_workout_submission WHERE pendingHash = :pendingHash LIMIT 1"
    )
    suspend fun findPendingByHash(pendingHash: String): PendingWorkoutSubmissionEntity?

    @Upsert
    suspend fun upsert(row: PendingWorkoutSubmissionEntity)

    @Query("UPDATE pending_workout_submission SET status = :status WHERE submissionId = :submissionId")
    suspend fun updateStatus(submissionId: String, status: String)

    @Query(
        "UPDATE pending_workout_submission SET status = :status, pendingHash = NULL " +
            "WHERE submissionId = :submissionId"
    )
    suspend fun updateStatusAndRelease(submissionId: String, status: String)

    @Query("DELETE FROM pending_workout_submission WHERE submissionId = :submissionId")
    suspend fun delete(submissionId: String)
}

@Dao
interface WorkoutSnapshotDao {
    @Query("SELECT * FROM workout_snapshot")
    fun observeSnapshots(): Flow<List<WorkoutSnapshotEntity>>

    @Query("SELECT * FROM workout_snapshot_exercise ORDER BY dateEpochDay, position")
    fun observeSnapshotExercises(): Flow<List<WorkoutSnapshotExerciseEntity>>

    @Query("SELECT * FROM workout_snapshot WHERE dateEpochDay = :dateEpochDay")
    suspend fun get(dateEpochDay: Long): WorkoutSnapshotEntity?

    @Query("SELECT * FROM workout_snapshot")
    suspend fun snapshots(): List<WorkoutSnapshotEntity>

    @Query("SELECT * FROM workout_snapshot_exercise")
    suspend fun snapshotExercises(): List<WorkoutSnapshotExerciseEntity>

    @Upsert
    suspend fun upsert(row: WorkoutSnapshotEntity)

    @Upsert
    suspend fun upsertExercises(rows: List<WorkoutSnapshotExerciseEntity>)
}
