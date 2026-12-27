package com.diabb.precioustracker.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.diabb.precioustracker.core.domain.AppSettings
import com.diabb.precioustracker.shared.domain.DomainConstants
import com.diabb.precioustracker.shared.domain.DomainValidation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private val Context.preciousDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "precious_v2_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Singleton
class PreferencesStore private constructor(private val dataStore: DataStore<Preferences>) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context.preciousDataStore)

    val settingsFlow: Flow<AppSettings> = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { prefs -> prefs.toAppSettings() }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun setGoalHours(hours: Int) {
        val clamped = hours.coerceIn(MIN_GOAL_HOURS, MAX_GOAL_HOURS)
        dataStore.edit { it[KEY_GOAL_HOURS] = clamped }
    }

    suspend fun setGoalNotifEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_GOAL_NOTIF] = enabled }
    }

    suspend fun setPauseNotifEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_PAUSE_NOTIF] = enabled }
    }

    suspend fun setMorningNotifEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_MORNING_NOTIF] = enabled }
    }

    suspend fun setMorningReminderTime(hour: Int, minute: Int) {
        dataStore.edit {
            it[KEY_MORNING_HOUR] = hour.coerceIn(0, MAX_HOUR)
            it[KEY_MORNING_MINUTE] = minute.coerceIn(0, MAX_MINUTE)
        }
    }

    suspend fun setEveningNotifEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_EVENING_NOTIF] = enabled }
    }

    suspend fun setEveningReminderTime(hour: Int, minute: Int) {
        dataStore.edit {
            it[KEY_EVENING_HOUR] = hour.coerceIn(0, MAX_HOUR)
            it[KEY_EVENING_MINUTE] = minute.coerceIn(0, MAX_MINUTE)
        }
    }

    suspend fun setNextTestOverride(date: Instant?) {
        dataStore.edit { prefs ->
            if (date == null) {
                prefs.remove(KEY_NEXT_TEST_OVERRIDE_MS)
            } else {
                prefs[KEY_NEXT_TEST_OVERRIDE_MS] = date.toEpochMilli()
            }
        }
    }

    suspend fun applySettings(settings: AppSettings) {
        dataStore.edit { prefs ->
            prefs[KEY_GOAL_HOURS] = settings.goalHours.coerceIn(MIN_GOAL_HOURS, MAX_GOAL_HOURS)
            prefs[KEY_GOAL_NOTIF] = settings.goalNotifEnabled
            prefs[KEY_PAUSE_NOTIF] = settings.pauseNotifEnabled
            prefs[KEY_MORNING_NOTIF] = settings.morningNotifEnabled
            prefs[KEY_MORNING_HOUR] = settings.morningHour.coerceIn(0, MAX_HOUR)
            prefs[KEY_MORNING_MINUTE] = settings.morningMinute.coerceIn(0, MAX_MINUTE)
            prefs[KEY_EVENING_NOTIF] = settings.eveningNotifEnabled
            prefs[KEY_EVENING_HOUR] = settings.eveningHour.coerceIn(0, MAX_HOUR)
            prefs[KEY_EVENING_MINUTE] = settings.eveningMinute.coerceIn(0, MAX_MINUTE)
            val override = settings.nextTestOverride
            if (override == null) {
                prefs.remove(KEY_NEXT_TEST_OVERRIDE_MS)
            } else {
                prefs[KEY_NEXT_TEST_OVERRIDE_MS] = override.toEpochMilli()
            }
        }
    }

    suspend fun clearOverrides() {
        dataStore.edit { it.remove(KEY_NEXT_TEST_OVERRIDE_MS) }
    }

    suspend fun hasRequestedLaunchPermissions(): Boolean = dataStore.data
        .catch { cause ->
            if (cause is IOException) emit(emptyPreferences()) else throw cause
        }
        .map { it[KEY_LAUNCH_PERMISSIONS_REQUESTED] ?: false }
        .first()

    suspend fun markLaunchPermissionsRequested() {
        dataStore.edit { it[KEY_LAUNCH_PERMISSIONS_REQUESTED] = true }
    }

    private fun Preferences.toAppSettings(): AppSettings = AppSettings(
        goalHours = (this[KEY_GOAL_HOURS] ?: DEFAULT_GOAL_HOURS).coerceIn(MIN_GOAL_HOURS, MAX_GOAL_HOURS),
        goalNotifEnabled = this[KEY_GOAL_NOTIF] ?: true,
        pauseNotifEnabled = this[KEY_PAUSE_NOTIF] ?: true,
        morningNotifEnabled = this[KEY_MORNING_NOTIF] ?: false,
        morningHour = (this[KEY_MORNING_HOUR] ?: DEFAULT_MORNING_HOUR).coerceIn(0, MAX_HOUR),
        morningMinute = (this[KEY_MORNING_MINUTE] ?: 0).coerceIn(0, MAX_MINUTE),
        eveningNotifEnabled = this[KEY_EVENING_NOTIF] ?: false,
        eveningHour = (this[KEY_EVENING_HOUR] ?: DEFAULT_EVENING_HOUR).coerceIn(0, MAX_HOUR),
        eveningMinute = (this[KEY_EVENING_MINUTE] ?: 0).coerceIn(0, MAX_MINUTE),
        nextTestOverride = this[KEY_NEXT_TEST_OVERRIDE_MS]?.let(Instant::ofEpochMilli),
    )

    companion object {
        const val DEFAULT_GOAL_HOURS = 15
        const val MIN_GOAL_HOURS = DomainConstants.MIN_GOAL_HOURS
        const val MAX_GOAL_HOURS = DomainConstants.MAX_GOAL_HOURS
        private const val DEFAULT_MORNING_HOUR = 8
        private const val DEFAULT_EVENING_HOUR = 21
        private const val MAX_HOUR = DomainValidation.MAX_HOUR
        private const val MAX_MINUTE = DomainValidation.MAX_MINUTE

        private val KEY_GOAL_HOURS = intPreferencesKey("goal_hours")
        private val KEY_GOAL_NOTIF = booleanPreferencesKey("goal_notif_enabled")
        private val KEY_PAUSE_NOTIF = booleanPreferencesKey("pause_notif_enabled")
        private val KEY_MORNING_NOTIF = booleanPreferencesKey("morning_notif_enabled")
        private val KEY_MORNING_HOUR = intPreferencesKey("morning_hour")
        private val KEY_MORNING_MINUTE = intPreferencesKey("morning_minute")
        private val KEY_EVENING_NOTIF = booleanPreferencesKey("evening_notif_enabled")
        private val KEY_EVENING_HOUR = intPreferencesKey("evening_hour")
        private val KEY_EVENING_MINUTE = intPreferencesKey("evening_minute")
        private val KEY_NEXT_TEST_OVERRIDE_MS = longPreferencesKey("next_test_override_ms")
        private val KEY_LAUNCH_PERMISSIONS_REQUESTED = booleanPreferencesKey("launch_permissions_requested")

        fun forTesting(dataStore: DataStore<Preferences>): PreferencesStore = PreferencesStore(dataStore)
    }
}
