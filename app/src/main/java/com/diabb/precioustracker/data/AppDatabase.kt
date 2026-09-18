package com.diabb.precioustracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
    version = 2,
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
                )
                    .addMigrations(migration1To2)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            db.execSQL(
                                """
                                CREATE UNIQUE INDEX IF NOT EXISTS index_single_active_session
                                ON tracking_sessions ((1))
                                WHERE status IN ('TRACKING', 'PAUSED')
                                """.trimIndent(),
                            )
                        }
                    })
                    .build()
                INSTANCE = instance
                instance
            }
        }

        /**
         * Migration v1 -> v2 : ajout de la colonne `isManual` marquant les sessions saisies
         * manuellement, afin que le calculateur de WearDay ne les traite pas comme une fin
         * de journée. Préserve l'historique existant (valeur par défaut `false`).
         */
        private val migration1To2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracking_sessions ADD COLUMN isManual INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE UNIQUE INDEX IF NOT EXISTS index_single_active_session
                    ON tracking_sessions ((1))
                    WHERE status IN ('TRACKING', 'PAUSED')
                    """.trimIndent(),
                )
            }
        }
    }
}
