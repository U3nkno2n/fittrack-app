package com.fittrack.app.data

import androidx.room.withTransaction
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.GoalChoices
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import com.fittrack.app.tracking.TrackingContinuity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StepRepository(
    private val database: AppDatabase,
    private val settingsStore: SettingsStore
) {
    private val dailyDao = database.dailyActivityDao()
    private val exerciseCompletionDao = database.exerciseCompletionDao()
    private val sensorDao = database.sensorStateDao()
    private val scheduleDao = database.weeklyScheduleDao()
    private val sessionDao = database.trackingSessionDao()

    /** The versioned workout plans, the pending submissions and the historical snapshots. */
    val workoutPlanRepository: WorkoutPlanRepository = WorkoutPlanRepository(database)

    val settingsFlow: Flow<AppSettings> = settingsStore.settings

    val scheduleFlow: Flow<WeeklySchedule> = scheduleDao.observeAll().map { rows ->
        WeeklySchedule.fromMap(rows.associate { it.dayOfWeek to DayType.valueOf(it.dayType) })
    }

    val dailyRowsFlow: Flow<List<DailyActivityEntity>> = dailyDao.observeAll()

    val exerciseCompletionRowsFlow: Flow<List<ExerciseCompletionEntity>> =
        exerciseCompletionDao.observeAll()

    fun observeToday(): Flow<DailyActivityEntity?> =
        dailyDao.observeAll().map { rows -> rows.firstOrNull { it.dateEpochDay == LocalDate.now().toEpochDay() } }

    fun observeAll(): Flow<List<DailyActivityEntity>> = dailyDao.observeAll()

    suspend fun addSteps(day: Long, delta: Int) {
        database.withTransaction {
            val current = dailyDao.getByDay(day)
            dailyDao.upsert(
                (current ?: DailyActivityEntity(dateEpochDay = day)).copy(
                    steps = (current?.steps ?: 0) + delta,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun recordSteps(day: Long, delta: Int, state: SensorStateEntity) {
        database.withTransaction {
            val current = dailyDao.getByDay(day)
            dailyDao.upsert(
                (current ?: DailyActivityEntity(dateEpochDay = day)).copy(
                    steps = (current?.steps ?: 0) + delta,
                    updatedAt = System.currentTimeMillis()
                )
            )
            sensorDao.upsert(state)
        }
    }

    /**
     * Records a check-off and captures the prescription of the date.
     *
     * The snapshot is written for past dates only and never rewritten, so the record of a day
     * stays exactly as it was.
     */
    suspend fun setExerciseCompleted(
        date: LocalDate,
        exerciseId: String,
        completed: Boolean,
        today: LocalDate = LocalDate.now()
    ) {
        require(exerciseId.isNotBlank()) { "Exercise id must not be blank" }
        database.withTransaction {
            exerciseCompletionDao.upsert(
                ExerciseCompletionEntity(
                    dateEpochDay = date.toEpochDay(),
                    exerciseId = exerciseId,
                    completed = completed,
                    updatedAt = System.currentTimeMillis()
                )
            )
            workoutPlanRepository.captureSnapshotLocked(date, today)
        }
    }

    suspend fun setTrackingStatus(day: Long, status: TrackingStatus) {
        database.withTransaction {
            val current = dailyDao.getByDay(day)
            val merged = TrackingStatus.merge(current?.let { statusOf(it.trackingStatus) }, status)
            dailyDao.upsert(
                (current ?: DailyActivityEntity(dateEpochDay = day)).copy(
                    trackingStatus = merged.name,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun loadSensorState(): SensorStateEntity? = sensorDao.get()

    suspend fun saveSensorState(state: SensorStateEntity) = sensorDao.upsert(state)

    suspend fun touchSensorState(nowMs: Long) {
        database.withTransaction {
            val current = sensorDao.get() ?: return@withTransaction
            sensorDao.upsert(current.copy(lastSyncAt = nowMs))
        }
    }

    suspend fun saveSetup(goal: Int, schedule: WeeklySchedule, historyStart: LocalDate) {
        require(GoalChoices.isValid(goal)) { "Unsupported goal: $goal" }
        require(schedule.isComplete) { "Schedule must cover all seven weekdays" }
        writeSchedule(schedule)
        settingsStore.setGoal(goal)
        settingsStore.setHistoryStartEpochDayIfAbsent(historyStart.toEpochDay())
        settingsStore.setSetupComplete(true)
    }

    suspend fun updateGoal(goal: Int) {
        require(GoalChoices.isValid(goal)) { "Unsupported goal: $goal" }
        settingsStore.setGoal(goal)
    }

    suspend fun updateSchedule(schedule: WeeklySchedule) {
        require(schedule.isComplete) { "Schedule must cover all seven weekdays" }
        writeSchedule(schedule)
    }

    private suspend fun writeSchedule(schedule: WeeklySchedule) {
        database.withTransaction {
            DayOfWeek.entries.forEach { day ->
                val dayType = schedule.byDayOfWeek.getValue(day.value)
                scheduleDao.upsert(WeeklyScheduleEntity(day.value, dayType.name))
            }
        }
    }

    /**
     * Stores the character of one date.
     *
     * The override belongs to the legacy programme and only decides the dates that no imported
     * plan covers. It is stored exactly as it was chosen, so no weekday is turned into a rest
     * day by a rule that lives outside of the plan data.
     */
    suspend fun setDayTypeOverride(date: LocalDate, dayType: DayType?) {
        database.withTransaction {
            val current = dailyDao.getByDay(date.toEpochDay())
                ?: DailyActivityEntity(dateEpochDay = date.toEpochDay())
            dailyDao.upsert(
                current.copy(
                    dayTypeOverride = dayType?.name,
                    classificationEdited = dayType != null,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun raiseLongestStreak(value: Int) = settingsStore.raiseLongestStreak(value)

    suspend fun setHistoryStartEpochDayIfAbsent(epochDay: Long) =
        settingsStore.setHistoryStartEpochDayIfAbsent(epochDay)

    suspend fun historyStartEpochDay(): Long? = settingsStore.current().historyStartEpochDay

    suspend fun setTrackingStartedAtIfAbsent(wallMs: Long) =
        settingsStore.setTrackingStartedAtIfAbsent(wallMs)

    suspend fun setExerciseTrackingStartEpochDayIfAbsent(epochDay: Long): Long =
        settingsStore.setExerciseTrackingStartEpochDayIfAbsent(epochDay)

    suspend fun loadTrackingSession(): TrackingSessionEntity? = sessionDao.get()

    suspend fun beginTrackingSession(nowMs: Long) {
        database.withTransaction {
            sessionDao.upsert(
                TrackingSessionEntity(id = 1, active = true, startedAt = nowMs, endedAt = null)
            )
        }
    }

    suspend fun endTrackingSession(nowMs: Long) {
        database.withTransaction {
            val current = sessionDao.get() ?: return@withTransaction
            sessionDao.upsert(current.copy(active = false, endedAt = nowMs))
        }
    }

    suspend fun markInterruption(
        lastContactWallMs: Long,
        nowWallMs: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ) {        val days = TrackingContinuity.interruptedDays(lastContactWallMs, nowWallMs, zone)
        if (days.isEmpty()) return
        val firstDay = days.first()
        val lastDay = days.last()
        database.withTransaction {
            days.forEach { day ->
                val status = TrackingContinuity.statusFor(day, firstDay, lastDay)
                val existing = dailyDao.getByDay(day)
                if (existing == null) {
                    dailyDao.upsert(
                        DailyActivityEntity(
                            dateEpochDay = day,
                            steps = 0,
                            trackingStatus = status.name,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                } else if (status == TrackingStatus.PARTIAL) {
                    val merged = TrackingStatus.merge(statusOf(existing.trackingStatus), status)
                    if (merged.name != existing.trackingStatus) {
                        dailyDao.upsert(
                            existing.copy(
                                trackingStatus = merged.name,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun reconcileTrackingSession(nowMs: Long): List<Long> {
        val session = loadTrackingSession()
        if (session?.active != true) return emptyList()
        val lastContact = sensorDao.get()?.lastSyncAt ?: return emptyList()
        val days = TrackingContinuity.interruptedDays(lastContact, nowMs)
        if (days.isEmpty()) return emptyList()
        markInterruption(lastContact, nowMs)
        return days
    }

    suspend fun markUntrackedHistoryGap(firstTrackedDay: Long) {
        val historyStart = settingsStore.current().historyStartEpochDay ?: return
        if (firstTrackedDay <= historyStart) return
        markUnobservedDays(historyStart, firstTrackedDay - 1)
    }

    /**
     * Records the days that were never observed as tracking gaps. Days that already hold a
     * record keep it, so recorded steps are never overwritten.
     */
    suspend fun markUnobservedDays(fromDay: Long, toDay: Long) {
        if (toDay < fromDay) return
        database.withTransaction {
            for (day in fromDay..toDay) {
                if (dailyDao.getByDay(day) == null) {
                    dailyDao.upsert(
                        DailyActivityEntity(
                            dateEpochDay = day,
                            steps = 0,
                            trackingStatus = TrackingStatus.NO_DATA.name,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }

    suspend fun backfillTrackingStartedAt() {
        if (settingsStore.current().trackingStartedAt != null) return
        val state = sensorDao.get() ?: return
        settingsStore.setTrackingStartedAtIfAbsent(state.epochId)
    }

    private fun statusOf(value: String): TrackingStatus? =
        runCatching { TrackingStatus.valueOf(value) }.getOrNull()
}
