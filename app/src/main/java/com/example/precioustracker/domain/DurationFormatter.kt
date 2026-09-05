package com.example.precioustracker.domain

import java.util.Locale

/**
 * Utilitaire centralisé de formattage de la durée.
 * Assure un affichage homogène à travers toute l'application (Écrans, Tuiles, Complications).
 */
object DurationFormatter {
    /** Format court "HH:mm", utilisé sur l'écran principal et la tuile. */
    fun formatHoursMinutes(millis: Long): String {
        val totalMinutes = millis / 60000
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return String.format(Locale.getDefault(), "%02d:%02d", hours, minutes)
    }

    /** Format verbeux "Xh Ym", utilisé dans l'historique et les notifications. */
    fun formatVerbose(millis: Long): String {
        val totalMinutes = millis / 60000
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return "${hours}h ${minutes}m"
    }

    /** Format en minutes seules, utilisé par la complication. */
    fun formatMinutesOnly(millis: Long): String {
        return "${millis / 60000} minutes"
    }
}
