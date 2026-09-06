package com.example.precioustracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Base de données Room principale de l'application.
 * Gère le stockage persistant des sessions et segments de suivi.
 */
@Database(
    entities = [
        TrackingSession::class,
        TrackingSegment::class,
        SpermTestResult::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trackingDao(): TrackingDao
    abstract fun spermTestDao(): SpermTestDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "tracker_database",
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
