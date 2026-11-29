package com.fittrack.app.data

/**
 * The SQL of the workout plan tables.
 *
 * The statements are the exact statements that Room uses to create the tables, so the migration
 * and a fresh installation end up with the same schema.
 */
object WorkoutPlanSchema {
    val CREATE_STATEMENTS = listOf(
        """
        CREATE TABLE IF NOT EXISTS `workout_plan` (`planId` TEXT NOT NULL, `origin` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`planId`))
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `workout_plan_version` (`versionId` TEXT NOT NULL, `planId` TEXT NOT NULL, `versionNumber` INTEGER NOT NULL, `name` TEXT NOT NULL, `description` TEXT, `durationWeeks` INTEGER NOT NULL, `effectiveStartEpochDay` INTEGER NOT NULL, `effectiveEndEpochDay` INTEGER, `status` TEXT NOT NULL, `source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`versionId`), FOREIGN KEY(`planId`) REFERENCES `workout_plan`(`planId`) ON UPDATE NO ACTION ON DELETE CASCADE )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `workout_plan_day` (`dayId` TEXT NOT NULL, `versionId` TEXT NOT NULL, `dayOfWeek` INTEGER NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`dayId`), FOREIGN KEY(`versionId`) REFERENCES `workout_plan_version`(`versionId`) ON UPDATE NO ACTION ON DELETE CASCADE )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `workout_plan_exercise` (`dayId` TEXT NOT NULL, `exerciseId` TEXT NOT NULL, `versionId` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT, `sets` INTEGER, `repetitions` INTEGER, `durationSeconds` INTEGER, `restSeconds` INTEGER, `position` INTEGER NOT NULL, PRIMARY KEY(`dayId`, `exerciseId`), FOREIGN KEY(`dayId`) REFERENCES `workout_plan_day`(`dayId`) ON UPDATE NO ACTION ON DELETE CASCADE )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `workout_plan_progression` (`progressionId` TEXT NOT NULL, `dayId` TEXT NOT NULL, `exerciseId` TEXT NOT NULL, `versionId` TEXT NOT NULL, `fromWeek` INTEGER NOT NULL, `toWeek` INTEGER NOT NULL, `sets` INTEGER, `repetitions` INTEGER, `durationSeconds` INTEGER, PRIMARY KEY(`progressionId`), FOREIGN KEY(`dayId`, `exerciseId`) REFERENCES `workout_plan_exercise`(`dayId`, `exerciseId`) ON UPDATE NO ACTION ON DELETE CASCADE )
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `pending_workout_submission` (`submissionId` TEXT NOT NULL, `planName` TEXT NOT NULL, `description` TEXT, `durationWeeks` INTEGER NOT NULL, `source` TEXT NOT NULL, `sourceName` TEXT, `submittedAt` INTEGER NOT NULL, `status` TEXT NOT NULL, `validationError` TEXT, `payloadJson` TEXT, `contentHash` TEXT NOT NULL, PRIMARY KEY(`submissionId`))
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `workout_snapshot` (`dateEpochDay` INTEGER NOT NULL, `versionId` TEXT, `planId` TEXT, `dayType` TEXT NOT NULL, `dayName` TEXT NOT NULL, `programmeWeek` INTEGER, `capturedAt` INTEGER NOT NULL, PRIMARY KEY(`dateEpochDay`))
        """.trimIndent(),
        """
        CREATE TABLE IF NOT EXISTS `workout_snapshot_exercise` (`dateEpochDay` INTEGER NOT NULL, `exerciseId` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT, `sets` INTEGER, `repetitions` INTEGER, `durationSeconds` INTEGER, `restSeconds` INTEGER, `position` INTEGER NOT NULL, PRIMARY KEY(`dateEpochDay`, `exerciseId`), FOREIGN KEY(`dateEpochDay`) REFERENCES `workout_snapshot`(`dateEpochDay`) ON UPDATE NO ACTION ON DELETE CASCADE )
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS `index_workout_plan_version_planId` ON `workout_plan_version` (`planId`)
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS `index_workout_plan_version_effectiveStartEpochDay` ON `workout_plan_version` (`effectiveStartEpochDay`)
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS `index_workout_plan_day_versionId` ON `workout_plan_day` (`versionId`)
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS `index_workout_plan_exercise_dayId` ON `workout_plan_exercise` (`dayId`)
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS `index_workout_plan_progression_dayId_exerciseId` ON `workout_plan_progression` (`dayId`, `exerciseId`)
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS `index_pending_workout_submission_status` ON `pending_workout_submission` (`status`)
        """.trimIndent(),
        """
        CREATE INDEX IF NOT EXISTS `index_workout_snapshot_exercise_dateEpochDay` ON `workout_snapshot_exercise` (`dateEpochDay`)
        """.trimIndent()
    )
}
