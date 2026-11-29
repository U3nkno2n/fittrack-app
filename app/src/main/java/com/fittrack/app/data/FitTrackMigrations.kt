package com.fittrack.app.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object FitTrackMigrations {
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE daily_activity ADD COLUMN classificationEdited INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE daily_activity ADD COLUMN dayTypeOverride TEXT")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `weekly_schedule` " +
                    "(`dayOfWeek` INTEGER NOT NULL, `dayType` TEXT NOT NULL, PRIMARY KEY(`dayOfWeek`))"
            )
        }
    }

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `tracking_session` " +
                    "(`id` INTEGER NOT NULL, `active` INTEGER NOT NULL, `startedAt` INTEGER NOT NULL, " +
                    "`endedAt` INTEGER, PRIMARY KEY(`id`))"
            )
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `exercise_completion` " +
                    "(`dateEpochDay` INTEGER NOT NULL, `exerciseId` TEXT NOT NULL, " +
                    "`completed` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`dateEpochDay`, `exerciseId`))"
            )
        }
    }

    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            WorkoutPlanSchema.CREATE_STATEMENTS.forEach(db::execSQL)
        }
    }
}
