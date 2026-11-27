package com.fittrack.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStoreFallbackTest {
    private class FlakyDataStore(
        private val firstRead: Preferences?,
        private val failure: Throwable
    ) : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow {
            firstRead?.let { emit(it) }
            throw failure
        }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(firstRead ?: emptyPreferences())
    }

    @Test
    fun readFailureKeepsTheLastKnownSettings() = runTest {
        val store = SettingsStore(
            FlakyDataStore(
                firstRead = mutablePreferencesOf(
                    intPreferencesKey("goal_steps") to 8000,
                    booleanPreferencesKey("setup_complete") to true
                ),
                failure = IOException("read failed")
            )
        )

        val values = store.settings.take(2).toList()

        assertEquals(2, values.size)
        assertEquals(8000, values[0].goalSteps)
        assertTrue(values[0].setupComplete)
        assertEquals(values[0], values[1])
    }

    @Test
    fun readFailureWithoutAnyKnownValueFallsBackToDefaults() = runTest {
        val store = SettingsStore(
            FlakyDataStore(firstRead = null, failure = IOException("read failed"))
        )

        val values = store.settings.take(1).toList()

        assertEquals(1, values.size)
        assertEquals(AppSettings(), values[0])
    }
}
