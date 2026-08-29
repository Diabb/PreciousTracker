package com.example.trackerano.data

import android.content.Context

class GoalPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("tracker_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_GOAL_HOURS = "daily_goal_hours"
        private const val KEY_NOTIF_GOAL = "notif_goal_reached"
        private const val KEY_NOTIF_REMINDER = "notif_pause_reminder"
        private const val KEY_THEME = "ui_theme"
        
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
}
