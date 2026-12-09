package com.claudereset.tracker.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "claude_reset_prefs"
)

data class PersistedTimerState(
    val sessionEndMillis: Long = 0L,
    val sessionDurationMillis: Long = FIVE_HOURS_MILLIS,
    val weeklyEndMillis: Long = 0L,
    val alarmModeEnabled: Boolean = false
) {
    companion object {
        const val FIVE_HOURS_MILLIS: Long = 5L * 60L * 60L * 1000L
    }
}

class TimerPreferences(private val context: Context) {

    private object Keys {
        val SESSION_END_MILLIS = longPreferencesKey("session_end_millis")
        val SESSION_DURATION_MILLIS = longPreferencesKey("session_duration_millis")
        val WEEKLY_END_MILLIS = longPreferencesKey("weekly_end_millis")
        val ALARM_MODE_ENABLED = booleanPreferencesKey("alarm_mode_enabled")
    }

    val stateFlow: Flow<PersistedTimerState> = context.dataStore.data.map { prefs ->
        PersistedTimerState(
            sessionEndMillis = prefs[Keys.SESSION_END_MILLIS] ?: 0L,
            sessionDurationMillis = prefs[Keys.SESSION_DURATION_MILLIS]
                ?: PersistedTimerState.FIVE_HOURS_MILLIS,
            weeklyEndMillis = prefs[Keys.WEEKLY_END_MILLIS] ?: 0L,
            alarmModeEnabled = prefs[Keys.ALARM_MODE_ENABLED] ?: false
        )
    }

    suspend fun getSnapshot(): PersistedTimerState = stateFlow.first()

    suspend fun saveSessionTimer(endMillis: Long, durationMillis: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SESSION_END_MILLIS] = endMillis
            prefs[Keys.SESSION_DURATION_MILLIS] = durationMillis.coerceAtLeast(1000L)
        }
    }

    suspend fun clearSessionTimer() {
        context.dataStore.edit { prefs ->
            prefs[Keys.SESSION_END_MILLIS] = 0L
            prefs[Keys.SESSION_DURATION_MILLIS] = PersistedTimerState.FIVE_HOURS_MILLIS
        }
    }

    suspend fun saveWeeklyTimer(endMillis: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.WEEKLY_END_MILLIS] = endMillis
        }
    }

    suspend fun clearWeeklyTimer() {
        context.dataStore.edit { prefs ->
            prefs[Keys.WEEKLY_END_MILLIS] = 0L
        }
    }

    suspend fun setAlarmMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ALARM_MODE_ENABLED] = enabled
        }
    }
}
