package com.example.precioustracker.data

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
        val NOTIF_END_OF_DAY = booleanPreferencesKey("notif_end_of_day")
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

        const val THEME_DARK = 0
        const val THEME_LIGHT = 1
    }

    private val data: Flow<Preferences> = dataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    /** Flux réactif de l'objectif de port quotidien en heures. */
    val goalHoursFlow: Flow<Int> = data.map { it[Keys.GOAL_HOURS] ?: DEFAULT_GOAL_HOURS }

    /** Récupère l'objectif quotidien en heures (ponctuel). */
    suspend fun getGoalHours(): Int = goalHoursFlow.first()

    /** Met à jour l'objectif quotidien en heures. */
    suspend fun setGoalHours(hours: Int) {
        dataStore.edit { it[Keys.GOAL_HOURS] = hours.coerceIn(MIN_GOAL_HOURS, MAX_GOAL_HOURS) }
    }

    /** Flux réactif du thème visuel. */
    val themeFlow: Flow<Int> = data.map { it[Keys.THEME] ?: THEME_DARK }

    /** Récupère l'identifiant du thème actuel. */
    suspend fun getTheme(): Int = themeFlow.first()

    /** Définit le thème de l'application. */
    suspend fun setTheme(theme: Int) {
        dataStore.edit { it[Keys.THEME] = theme }
    }

    /** Indique si la notification d'objectif atteint est activée. */
    suspend fun isGoalNotificationEnabled(): Boolean = data.map { it[Keys.NOTIF_GOAL] ?: true }.first()

    /** Active ou désactive la notification d'objectif atteint. */
    suspend fun setGoalNotificationEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIF_GOAL] = enabled }
    }

    /** Indique si les rappels de pause prolongée sont activés. */
    suspend fun isReminderNotificationEnabled(): Boolean = data.map { it[Keys.NOTIF_REMINDER] ?: true }.first()

    /** Active ou désactive les rappels de pause prolongée. */
    suspend fun setReminderNotificationEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIF_REMINDER] = enabled }
    }

    /** Indique si le rappel du matin est activé. */
    suspend fun isStartReminderEnabled(): Boolean = data.map { it[Keys.NOTIF_START_REMINDER] ?: false }.first()

    /** Active ou désactive le rappel du matin. */
    suspend fun setStartReminderEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIF_START_REMINDER] = enabled }
    }

    /** Indique si le rappel du soir est activé. */
    suspend fun isEndOfDayReminderEnabled(): Boolean = data.map { it[Keys.NOTIF_END_OF_DAY] ?: false }.first()

    /** Active ou désactive le rappel du soir. */
    suspend fun setEndOfDayReminderEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.NOTIF_END_OF_DAY] = enabled }
    }

    /** Indique si le suivi contraception/objectif est actif. */
    suspend fun isGoalTrackingActive(): Boolean = data.map { it[Keys.CONTRACEPTION_ACTIVE] ?: true }.first()

    /** Active ou désactive le suivi contraception global. */
    suspend fun setGoalTrackingActive(active: Boolean) {
        dataStore.edit { it[Keys.CONTRACEPTION_ACTIVE] = active }
    }

    /** Récupère l'heure programmée pour le rappel du matin (0-23). */
    suspend fun getStartReminderHour(): Int = data.map { it[Keys.START_REMINDER_HOUR] ?: 8 }.first()

    /** Récupère la minute programmée pour le rappel du matin (0-59). */
    suspend fun getStartReminderMinute(): Int = data.map { it[Keys.START_REMINDER_MINUTE] ?: 0 }.first()

    /** Enregistre l'heure et la minute du rappel du matin. */
    suspend fun setStartReminderTime(hour: Int, minute: Int) {
        dataStore.edit {
            it[Keys.START_REMINDER_HOUR] = hour
            it[Keys.START_REMINDER_MINUTE] = minute
        }
    }

    /** Récupère l'instant de début de la dernière WearDay ayant généré une notification d'objectif. */
    suspend fun getLastNotifiedWearDayStart(): Long = data.map { it[Keys.LAST_GOAL_NOTIFIED_WEAR_DAY_START] ?: -1L }.first()

    /** Enregistre l'instant de début de la WearDay notifiée pour éviter les doublons. */
    suspend fun setLastNotifiedWearDayStart(startEpochMillis: Long) {
        dataStore.edit { it[Keys.LAST_GOAL_NOTIFIED_WEAR_DAY_START] = startEpochMillis }
    }

    /** Récupère l'horodatage du dernier rappel de pause. */
    suspend fun getLastPauseNotifiedTime(): Long = data.map { it[Keys.LAST_PAUSE_NOTIF_TIME] ?: 0L }.first()

    /** Enregistre l'horodatage du dernier rappel de pause. */
    suspend fun setLastPauseNotifiedTime(timeMillis: Long) {
        dataStore.edit { it[Keys.LAST_PAUSE_NOTIF_TIME] = timeMillis }
    }

    /** Récupère l'ID de la dernière session pour laquelle un rappel de pause a été notifié. */
    suspend fun getLastPauseNotifiedSessionId(): Long = data.map { it[Keys.LAST_PAUSE_NOTIF_SESSION_ID] ?: -1L }.first()

    /** Enregistre l'ID de la session pour laquelle un rappel de pause a été notifié. */
    suspend fun setLastPauseNotifiedSessionId(sessionId: Long) {
        dataStore.edit { it[Keys.LAST_PAUSE_NOTIF_SESSION_ID] = sessionId }
    }

    /** Récupère la date de la dernière exécution de maintenance. */
    suspend fun getLastMaintenanceDate(): String = data.map { it[Keys.LAST_MAINTENANCE_DATE] ?: "" }.first()

    /** Enregistre la date de la dernière exécution de maintenance. */
    suspend fun setLastMaintenanceDate(date: String) {
        dataStore.edit { it[Keys.LAST_MAINTENANCE_DATE] = date }
    }

    /** Récupère la surdéfinition éventuelle de la date du prochain test médical. */
    suspend fun getNextTestDateOverride(): Instant? =
        data.map { it[Keys.NEXT_TEST_OVERRIDE] }.first()?.let { Instant.ofEpochMilli(it) }

    /** Enregistre ou efface la surdéfinition de la date du prochain test médical. */
    suspend fun setNextTestDateOverride(date: Instant?) {
        dataStore.edit {
            if (date == null) it.remove(Keys.NEXT_TEST_OVERRIDE) else it[Keys.NEXT_TEST_OVERRIDE] = date.toEpochMilli()
        }
    }
}
