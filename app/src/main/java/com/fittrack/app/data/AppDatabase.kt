package com.fittrack.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DailyActivityEntity::class, SensorStateEntity::class, WeeklyScheduleEntity::class],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dailyActivityDao(): DailyActivityDao

    abstract fun sensorStateDao(): SensorStateDao

    abstract fun weeklyScheduleDao(): WeeklyScheduleDao

    companion object {
        private const val NAME = "fittrack.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                    .addMigrations(FitTrackMigrations.MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
