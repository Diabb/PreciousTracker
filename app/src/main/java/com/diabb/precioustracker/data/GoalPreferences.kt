package com.diabb.precioustracker.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gestionnaire des préférences utilisateur stockées via Jetpack DataStore Preferences.
 * Centralise l'accès asynchrone aux réglages d'objectif, de thèmes et de notifications.
 */
@Singleton
class GoalPreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private object Keys {
        val GOAL_HOURS = intPreferencesKey("daily_goal_hours")
        val NOTIF_GOAL = booleanPreferencesKey("notif_goal_reached")
        val NOTIF_REMINDER = booleanPreferencesKey("notif_pause_reminder")
        val NOTIF_START_REMINDER = booleanPreferencesKey("notif_start_reminder")
        val CONTRACEPTION_ACTIVE = booleanPreferencesKey("contraception_active")
        val START_REMINDER_HOUR = intPreferencesKey("start_reminder_hour")
        val START_REMINDER_MINUTE = intPreferencesKey("start_reminder_minute")
        val THEME = intPreferencesKey("ui_theme")
        val LAST_GOAL_NOTIF_DATE = stringPreferencesKey("last_goal_notified_date")
        val LAST_GOAL_NOTIFIED_WEAR_DAY_START = longPreferencesKey("last_goal_notified_wear_day_start")
        val LAST_PAUSE_NOTIF_TIME = longPreferencesKey("last_pause_notified_time")
        val LAST_PAUSE_NOTIF_SESSION_ID = longPreferencesKey("last_pause_notified_session_id")
        val LAST_MAINTENANCE_DATE = stringPreferencesKey("last_maintenance_run_date")
        val NEXT_TEST_OVERRIDE = longPreferencesKey("next_test_date_override")
    }

    companion object {
        const val DEFAULT_GOAL_HOURS = 15
        const val MIN_GOAL_HOURS = 1
        const val MAX_GOAL_HOURS = 24
        const val DEFAULT_START_REMINDER_HOUR = 8
        const val DEFAULT_START_REMINDER_MINUTE = 0

        const val THEME_DARK = 0
        const val THEME_LIGHT = 1
    }

    private val data: Flow<Preferences> = dataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val goalHoursFlow: Flow<Int> = data.map { it[Keys.GOAL_HOURS] ?: DEFAULT_GOAL_HOURS }

    suspend fun getGoalHours(): Int = goalHoursFlow.first()

    suspend fun setGoalHours(hours: Int) {
        dataStore.edit { it[Keys.GOAL_HOURS] = hours.coerceIn(MIN_GOAL_HOURS, MAX_GOAL_HOURS) }
    }

    val themeFlow: Flow<Int> = data.map { it[Keys.THEME] ?: THEME_DARK }

    suspend fun getTheme(): Int = themeFlow.first()

    suspend fun setTheme(theme: Int) {
        dataStore.edit { it[Keys.THEME] = theme }
    }

    suspend fun isGoalNotificationEnabled(): Boolean = data.map { it[Keys.NOTIF_GOAL] ?: true }.first()

    suspend fun setGoalNotificationEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIF_GOAL] = enabled }
    }

    suspend fun isReminderNotificationEnabled(): Boolean = data.map { it[Keys.NOTIF_REMINDER] ?: true }.first()

    suspend fun setReminderNotificationEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIF_REMINDER] = enabled }
    }

    suspend fun isStartReminderEnabled(): Boolean = data.map { it[Keys.NOTIF_START_REMINDER] ?: false }.first()

    suspend fun setStartReminderEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIF_START_REMINDER] = enabled }
    }

    suspend fun isGoalTrackingActive(): Boolean = data.map { it[Keys.CONTRACEPTION_ACTIVE] ?: true }.first()

    suspend fun setGoalTrackingActive(active: Boolean) {
        dataStore.edit { it[Keys.CONTRACEPTION_ACTIVE] = active }
    }

    /** Récupère l'heure programmée pour le rappel du matin (0-23). */
    suspend fun getStartReminderHour(): Int = data.map { it[Keys.START_REMINDER_HOUR] ?: DEFAULT_START_REMINDER_HOUR }.first()

    /** Récupère la minute programmée pour le rappel du matin (0-59). */
    suspend fun getStartReminderMinute(): Int = data.map { it[Keys.START_REMINDER_MINUTE] ?: DEFAULT_START_REMINDER_MINUTE }.first()

    suspend fun setStartReminderTime(hour: Int, minute: Int) {
        dataStore.edit {
            it[Keys.START_REMINDER_HOUR] = hour
            it[Keys.START_REMINDER_MINUTE] = minute
        }
    }

    suspend fun getLastNotifiedWearDayStart(): Long = data.map { it[Keys.LAST_GOAL_NOTIFIED_WEAR_DAY_START] ?: -1L }.first()

    suspend fun setLastNotifiedWearDayStart(startEpochMillis: Long) {
        dataStore.edit { it[Keys.LAST_GOAL_NOTIFIED_WEAR_DAY_START] = startEpochMillis }
    }

    suspend fun getLastPauseNotifiedTime(): Long = data.map { it[Keys.LAST_PAUSE_NOTIF_TIME] ?: 0L }.first()

    suspend fun setLastPauseNotifiedTime(timeMillis: Long) {
        dataStore.edit { it[Keys.LAST_PAUSE_NOTIF_TIME] = timeMillis }
    }

    suspend fun getLastPauseNotifiedSessionId(): Long = data.map { it[Keys.LAST_PAUSE_NOTIF_SESSION_ID] ?: -1L }.first()

    suspend fun setLastPauseNotifiedSessionId(sessionId: Long) {
        dataStore.edit { it[Keys.LAST_PAUSE_NOTIF_SESSION_ID] = sessionId }
    }

    suspend fun getLastMaintenanceDate(): String = data.map { it[Keys.LAST_MAINTENANCE_DATE] ?: "" }.first()

    suspend fun setLastMaintenanceDate(date: String) {
        dataStore.edit { it[Keys.LAST_MAINTENANCE_DATE] = date }
    }

    suspend fun getNextTestDateOverride(): Instant? =
        data.map { it[Keys.NEXT_TEST_OVERRIDE] }.first()?.let { Instant.ofEpochMilli(it) }

    suspend fun setNextTestDateOverride(date: Instant?) {
        dataStore.edit {
            if (date == null) it.remove(Keys.NEXT_TEST_OVERRIDE) else it[Keys.NEXT_TEST_OVERRIDE] = date.toEpochMilli()
        }
    }
}
