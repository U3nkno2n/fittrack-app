package com.fittrack.app.data

import androidx.room.withTransaction
import com.fittrack.app.domain.DayType
import com.fittrack.app.domain.TrackingStatus
import com.fittrack.app.domain.WeeklySchedule
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class StepRepository(
    private val database: AppDatabase,
    private val settingsStore: SettingsStore
) {
    private val dailyDao = database.dailyActivityDao()
    private val sensorDao = database.sensorStateDao()
    private val scheduleDao = database.weeklyScheduleDao()

    val settingsFlow: Flow<AppSettings> = settingsStore.settings

    val scheduleFlow: Flow<WeeklySchedule> = scheduleDao.observeAll().map { rows ->
        WeeklySchedule.fromMap(rows.associate { it.dayOfWeek to DayType.valueOf(it.dayType) })
    }

    val dailyRowsFlow: Flow<List<DailyActivityEntity>> = dailyDao.observeAll()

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

    suspend fun setTrackingStatus(day: Long, status: TrackingStatus) {
        database.withTransaction {
            val current = dailyDao.getByDay(day) ?: DailyActivityEntity(dateEpochDay = day)
            dailyDao.upsert(
                current.copy(
                    trackingStatus = status.name,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun loadSensorState(): SensorStateEntity? = sensorDao.get()

    suspend fun saveSensorState(state: SensorStateEntity) = sensorDao.upsert(state)

    suspend fun saveSetup(goal: Int, schedule: WeeklySchedule, historyStart: LocalDate) {
        settingsStore.setGoal(goal)
        schedule.byDayOfWeek.forEach { (dayOfWeek, dayType) ->
            scheduleDao.upsert(WeeklyScheduleEntity(dayOfWeek, dayType.name))
        }
        settingsStore.setHistoryStartEpochDayIfAbsent(historyStart.toEpochDay())
        settingsStore.setSetupComplete(true)
    }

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

    suspend fun setLongestStreak(value: Int) = settingsStore.setLongestStreak(value)

    suspend fun setHistoryStartEpochDayIfAbsent(epochDay: Long) =
        settingsStore.setHistoryStartEpochDayIfAbsent(epochDay)

    suspend fun setTrackingStartedAtIfAbsent(wallMs: Long) =
        settingsStore.setTrackingStartedAtIfAbsent(wallMs)
}
