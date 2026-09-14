package com.diabb.precioustracker.domain

const val PAUSE_WINDOW_HOURS = 2L

/**
 * Utilitaire de calcul pour transformer les durées de port en progression d'objectif.
 */
class GoalCalculator(private val goalHours: Int = 15) {
    val dailyGoalMillis: Long get() = goalHours * 60 * 60 * 1000L

    fun calculateProgress(totalDurationMillis: Long): Float {
        return (totalDurationMillis.toFloat() / dailyGoalMillis).coerceAtMost(1.0f)
    }

    fun isGoalReached(totalDurationMillis: Long): Boolean {
        return totalDurationMillis >= dailyGoalMillis
    }
}
