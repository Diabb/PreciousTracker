package com.example.precioustracker.notifications

import android.content.Context
import androidx.work.WorkManager
import com.example.precioustracker.data.GoalPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ancien rappel de fin de journée (désactivé à la demande de l'utilisateur).
 */
@Singleton
class EndOfDayReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val goalPreferences: GoalPreferences
) {

    suspend fun schedule() {
        cancel()
    }

    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    companion object {
        private const val WORK_NAME = "end_of_day_reminder_work"
    }
}
