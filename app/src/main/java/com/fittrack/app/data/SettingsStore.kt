package com.fittrack.app.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

private val Context.fitTrackSettingsStore by preferencesDataStore(name = "fittrack_settings")

data class AppSettings(
    val goalSteps: Int? = null,
    val longestStreak: Int = 0,
    val setupComplete: Boolean = false,
    val historyStartEpochDay: Long? = null,
    val trackingStartedAt: Long? = null,
    val exerciseTrackingStartEpochDay: Long? = null,
    val sensorDeviceId: String? = null
)

class SettingsStore(private val dataStore: DataStore<Preferences>) {
    constructor(context: Context) : this(context.fitTrackSettingsStore)

    private object Keys {
        val GOAL_STEPS = intPreferencesKey("goal_steps")
        val LONGEST_STREAK = intPreferencesKey("longest_streak")
        val SETUP_COMPLETE = booleanPreferencesKey("setup_complete")
        val HISTORY_START = longPreferencesKey("history_start_epoch_day")
        val TRACKING_STARTED_AT = longPreferencesKey("tracking_started_at")
        val EXERCISE_TRACKING_START = longPreferencesKey("exercise_tracking_start_epoch_day")
        val SENSOR_DEVICE_ID = stringPreferencesKey("sensor_device_id")
    }

    @Volatile
    private var lastGoodPreferences: Preferences? = null

    val settings: Flow<AppSettings> = dataStore.data
        .onEach { preferences -> lastGoodPreferences = preferences }
        .catch { error ->
            Log.e(TAG, "Failed to read settings, keeping the last known values", error)
            emit(lastGoodPreferences ?: emptyPreferences())
        }
        .map { preferences ->
            AppSettings(
                goalSteps = preferences[Keys.GOAL_STEPS],
                longestStreak = preferences[Keys.LONGEST_STREAK] ?: 0,
                setupComplete = preferences[Keys.SETUP_COMPLETE] ?: false,
                historyStartEpochDay = preferences[Keys.HISTORY_START],
                trackingStartedAt = preferences[Keys.TRACKING_STARTED_AT],
                exerciseTrackingStartEpochDay = preferences[Keys.EXERCISE_TRACKING_START],
                sensorDeviceId = preferences[Keys.SENSOR_DEVICE_ID]
            )
        }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setGoal(goal: Int) {
        dataStore.edit { it[Keys.GOAL_STEPS] = goal }
    }

    suspend fun raiseLongestStreak(value: Int) {
        dataStore.edit { preferences ->
            val stored = preferences[Keys.LONGEST_STREAK] ?: 0
            if (value > stored) {
                preferences[Keys.LONGEST_STREAK] = value
            }
        }
    }

    suspend fun setSetupComplete(value: Boolean) {
        dataStore.edit { it[Keys.SETUP_COMPLETE] = value }
    }

    suspend fun setHistoryStartEpochDayIfAbsent(epochDay: Long) {
        dataStore.edit { preferences ->
            if (preferences[Keys.HISTORY_START] == null) {
                preferences[Keys.HISTORY_START] = epochDay
            }
        }
    }

    suspend fun setTrackingStartedAtIfAbsent(wallMs: Long) {
        dataStore.edit { preferences ->
            if (preferences[Keys.TRACKING_STARTED_AT] == null) {
                preferences[Keys.TRACKING_STARTED_AT] = wallMs
            }
        }
    }

    suspend fun setSensorDeviceId(deviceId: String) {
        dataStore.edit { it[Keys.SENSOR_DEVICE_ID] = deviceId }
    }

    suspend fun setExerciseTrackingStartEpochDayIfAbsent(epochDay: Long): Long {
        val preferences = dataStore.edit { preferences ->
            if (preferences[Keys.EXERCISE_TRACKING_START] == null) {
                preferences[Keys.EXERCISE_TRACKING_START] = epochDay
            }
        }
        return checkNotNull(preferences[Keys.EXERCISE_TRACKING_START])
    }

    companion object {
        private const val TAG = "FitTrack"
    }
}
