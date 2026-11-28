package com.diabb.precioustracker.core.data

import androidx.room.TypeConverter
import java.time.Instant

class Converters {
    @TypeConverter
    fun fromEpochMillis(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun instantToEpochMillis(instant: Instant?): Long? = instant?.toEpochMilli()

    @TypeConverter
    fun fromSessionState(value: String?): SessionState? =
        value?.let { runCatching { SessionState.valueOf(it) }.getOrDefault(SessionState.COMPLETED) }

    @TypeConverter
    fun sessionStateToString(state: SessionState?): String? = state?.name
}
