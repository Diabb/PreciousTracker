package com.example.precioustracker.data

import android.content.Context
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.onStart
import java.time.Instant

/**
 * Gestionnaire des préférences utilisateur stockées via SharedPreferences.
 * Centralise l'accès aux réglages d'objectif, de thèmes et de notifications.
 */
class GoalPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("tracker_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_GOAL_HOURS = "daily_goal_hours"
        private const val KEY_NOTIF_GOAL = "notif_goal_reached"
        private const val KEY_NOTIF_REMINDER = "notif_pause_reminder"
        private const val KEY_NOTIF_START_REMINDER = "notif_start_reminder"
        private const val KEY_NOTIF_END_OF_DAY = "notif_end_of_day"
        private const val KEY_CONTRACEPTION_ACTIVE = "contraception_active"
        private const val KEY_START_REMINDER_HOUR = "start_reminder_hour"
        private const val KEY_START_REMINDER_MINUTE = "start_reminder_minute"
        private const val KEY_THEME = "ui_theme"
        private const val KEY_LAST_GOAL_NOTIF_DATE = "last_goal_notified_date"
        private const val KEY_LAST_PAUSE_NOTIF_TIME = "last_pause_notified_time"
        private const val KEY_LAST_PAUSE_NOTIF_SESSION_ID = "last_pause_notified_session_id"
        private const val KEY_LAST_MAINTENANCE_DATE = "last_maintenance_run_date"
        private const val KEY_NEXT_TEST_OVERRIDE = "next_test_date_override"
        
        const val DEFAULT_GOAL_HOURS = 15
        const val MIN_GOAL_HOURS = 1
        const val MAX_GOAL_HOURS = 24

        const val THEME_DARK = 0
        const val THEME_LIGHT = 1
    }

    fun getTheme(): Int = prefs.getInt(KEY_THEME, THEME_DARK)
    fun setTheme(theme: Int) = prefs.edit().putInt(KEY_THEME, theme).apply()

    fun getGoalHours(): Int = prefs.getInt(KEY_GOAL_HOURS, DEFAULT_GOAL_HOURS)

    /**
     * Observe dynamiquement les changements de l'objectif quotidien.
     */
    fun getGoalHoursFlow(): Flow<Int> = callbackFlow {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == KEY_GOAL_HOURS) {
                trySend(p.getInt(key, DEFAULT_GOAL_HOURS))
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.onStart { emit(getGoalHours()) }

    fun setGoalHours(hours: Int) {
        prefs.edit().putInt(KEY_GOAL_HOURS, hours.coerceIn(MIN_GOAL_HOURS, MAX_GOAL_HOURS)).apply()
    }

    fun isGoalNotificationEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_GOAL, true)
    fun setGoalNotificationEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_GOAL, enabled).apply()

    fun isReminderNotificationEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_REMINDER, true)
    fun setReminderNotificationEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_REMINDER, enabled).apply()

    fun isStartReminderEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_START_REMINDER, false)
    fun setStartReminderEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_START_REMINDER, enabled).apply()

    fun isEndOfDayReminderEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_END_OF_DAY, false)
    fun setEndOfDayReminderEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_END_OF_DAY, enabled).apply()

    fun isGoalTrackingActive(): Boolean = prefs.getBoolean(KEY_CONTRACEPTION_ACTIVE, true)
    fun setGoalTrackingActive(active: Boolean) = prefs.edit().putBoolean(KEY_CONTRACEPTION_ACTIVE, active).apply()

    fun getStartReminderHour(): Int = prefs.getInt(KEY_START_REMINDER_HOUR, 8)
    fun getStartReminderMinute(): Int = prefs.getInt(KEY_START_REMINDER_MINUTE, 0)

    fun setStartReminderTime(hour: Int, minute: Int) {
        prefs.edit()
            .putInt(KEY_START_REMINDER_HOUR, hour)
            .putInt(KEY_START_REMINDER_MINUTE, minute)
            .apply()
    }

    // --- Suivi des Notifications (Déduplication) ---

    fun getLastGoalNotifiedDate(): String = prefs.getString(KEY_LAST_GOAL_NOTIF_DATE, "") ?: ""
    fun setLastGoalNotifiedDate(date: String) = prefs.edit().putString(KEY_LAST_GOAL_NOTIF_DATE, date).apply()

    fun getLastPauseNotifiedTime(): Long = prefs.getLong(KEY_LAST_PAUSE_NOTIF_TIME, 0L)
    fun setLastPauseNotifiedTime(timeMillis: Long) = prefs.edit().putLong(KEY_LAST_PAUSE_NOTIF_TIME, timeMillis).apply()

    fun getLastPauseNotifiedSessionId(): Long = prefs.getLong(KEY_LAST_PAUSE_NOTIF_SESSION_ID, -1L)
    fun setLastPauseNotifiedSessionId(sessionId: Long) = prefs.edit().putLong(KEY_LAST_PAUSE_NOTIF_SESSION_ID, sessionId).apply()

    fun getLastMaintenanceDate(): String = prefs.getString(KEY_LAST_MAINTENANCE_DATE, "") ?: ""
    fun setLastMaintenanceDate(date: String) = prefs.edit().putString(KEY_LAST_MAINTENANCE_DATE, date).apply()

    fun getNextTestDateOverride(): Instant? {
        val millis = prefs.getLong(KEY_NEXT_TEST_OVERRIDE, -1L)
        return if (millis == -1L) null else Instant.ofEpochMilli(millis)
    }

    fun setNextTestDateOverride(date: Instant?) {
        prefs.edit().apply {
            if (date == null) remove(KEY_NEXT_TEST_OVERRIDE) else putLong(KEY_NEXT_TEST_OVERRIDE, date.toEpochMilli())
        }.apply()
    }
}
