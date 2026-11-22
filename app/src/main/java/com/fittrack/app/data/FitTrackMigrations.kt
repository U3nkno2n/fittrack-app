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
}
