package com.example.precioustracker.data

import android.content.Context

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
        private const val KEY_THEME = "ui_theme"
        private const val KEY_LAST_GOAL_NOTIF_DATE = "last_goal_notified_date"
        private const val KEY_LAST_PAUSE_NOTIF_TIME = "last_pause_notified_time"
        private const val KEY_LAST_PAUSE_NOTIF_SESSION_ID = "last_pause_notified_session_id"
        
        const val DEFAULT_GOAL_HOURS = 15
        const val MIN_GOAL_HOURS = 1
        const val MAX_GOAL_HOURS = 24

        const val THEME_DARK = 0
        const val THEME_LIGHT = 1
    }

    fun getTheme(): Int = prefs.getInt(KEY_THEME, THEME_DARK)
    fun setTheme(theme: Int) = prefs.edit().putInt(KEY_THEME, theme).apply()

    fun getGoalHours(): Int = prefs.getInt(KEY_GOAL_HOURS, DEFAULT_GOAL_HOURS)

    fun setGoalHours(hours: Int) {
        prefs.edit().putInt(KEY_GOAL_HOURS, hours.coerceIn(MIN_GOAL_HOURS, MAX_GOAL_HOURS)).apply()
    }

    fun isGoalNotificationEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_GOAL, true)
    fun setGoalNotificationEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_GOAL, enabled).apply()

    fun isReminderNotificationEnabled(): Boolean = prefs.getBoolean(KEY_NOTIF_REMINDER, true)
    fun setReminderNotificationEnabled(enabled: Boolean) = prefs.edit().putBoolean(KEY_NOTIF_REMINDER, enabled).apply()

    // --- Suivi des Notifications (Déduplication) ---

    fun getLastGoalNotifiedDate(): String = prefs.getString(KEY_LAST_GOAL_NOTIF_DATE, "") ?: ""
    fun setLastGoalNotifiedDate(date: String) = prefs.edit().putString(KEY_LAST_GOAL_NOTIF_DATE, date).apply()

    fun getLastPauseNotifiedTime(): Long = prefs.getLong(KEY_LAST_PAUSE_NOTIF_TIME, 0L)
    fun setLastPauseNotifiedTime(timeMillis: Long) = prefs.edit().putLong(KEY_LAST_PAUSE_NOTIF_TIME, timeMillis).apply()

    fun getLastPauseNotifiedSessionId(): Long = prefs.getLong(KEY_LAST_PAUSE_NOTIF_SESSION_ID, -1L)
    fun setLastPauseNotifiedSessionId(sessionId: Long) = prefs.edit().putLong(KEY_LAST_PAUSE_NOTIF_SESSION_ID, sessionId).apply()
}
