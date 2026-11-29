package com.fittrack.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withTimeoutOrNull

class TestSettingsStore(val store: SettingsStore, private val scope: CoroutineScope) {
    suspend fun release() {
        scope.cancel()
        withTimeoutOrNull(RELEASE_TIMEOUT_MILLIS) {
            scope.coroutineContext[Job]?.join()
        }
    }

    private companion object {
        const val RELEASE_TIMEOUT_MILLIS = 5_000L
    }
}

object TestEnvironment {
    fun database(context: Context, name: String): AppDatabase {
        val database = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(
                FitTrackMigrations.MIGRATION_1_2,
                FitTrackMigrations.MIGRATION_2_3,
                FitTrackMigrations.MIGRATION_3_4,
                FitTrackMigrations.MIGRATION_4_5,
                FitTrackMigrations.MIGRATION_5_6
            )
            .build()
        database.openHelper.writableDatabase
        return database
    }

    fun settings(context: Context, name: String, reset: Boolean = true): TestSettingsStore {
        val file = File(context.cacheDir, name)
        if (reset) file.delete()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(scope = scope) { file }
        return TestSettingsStore(SettingsStore(dataStore), scope)
    }

    fun deleteDatabase(context: Context, name: String) {
        context.deleteDatabase(name)
        context.getDatabasePath(name).parentFile?.listFiles()
            ?.filter { it.name.startsWith(name) }
            ?.forEach { it.delete() }
    }
}
