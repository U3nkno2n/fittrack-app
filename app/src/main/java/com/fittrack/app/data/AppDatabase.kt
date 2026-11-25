package com.fittrack.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DailyActivityEntity::class,
        ExerciseCompletionEntity::class,
        SensorStateEntity::class,
        WeeklyScheduleEntity::class,
        TrackingSessionEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dailyActivityDao(): DailyActivityDao

    abstract fun exerciseCompletionDao(): ExerciseCompletionDao

    abstract fun sensorStateDao(): SensorStateDao

    abstract fun weeklyScheduleDao(): WeeklyScheduleDao

    abstract fun trackingSessionDao(): TrackingSessionDao

    companion object {
        private const val NAME = "fittrack.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                    .addMigrations(
                        FitTrackMigrations.MIGRATION_1_2,
                        FitTrackMigrations.MIGRATION_2_3,
                        FitTrackMigrations.MIGRATION_3_4
                    )
                    .build()
                    .also { instance = it }
            }
    }
}
