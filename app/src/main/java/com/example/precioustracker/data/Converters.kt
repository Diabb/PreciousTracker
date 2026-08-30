package com.example.precioustracker.data

import androidx.room.TypeConverter
import java.time.Instant

/**
 * Convertisseurs Room pour la gestion des types complexes (Instant).
 */
class Converters {
    @TypeConverter
    fun fromTimestamp(value: Long?): Instant? {
        return value?.let { Instant.ofEpochMilli(it) }
    }

    @TypeConverter
    fun dateToTimestamp(date: Instant?): Long? {
        return date?.toEpochMilli()
    }

    @TypeConverter
    fun fromStatus(value: String): SessionStatus {
        return SessionStatus.valueOf(value)
    }

    @TypeConverter
    fun statusToString(status: SessionStatus): String {
        return status.name
    }
}
