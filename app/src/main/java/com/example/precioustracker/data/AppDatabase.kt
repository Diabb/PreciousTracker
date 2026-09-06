package com.example.precioustracker.data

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
@Database(entities = [TrackingSession::class, TrackingSegment::class, SpermTestResult::class], version = 9, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trackingDao(): TrackingDao
    abstract fun spermTestDao(): SpermTestDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // No schema changes in this version, but we increment to manage migrations properly
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Nettoyage défensif : si plusieurs sessions actives existent, 
                // on clôture les plus anciennes et on ne garde que la plus récente.
                db.execSQL(
                    """
                    UPDATE tracking_sessions 
                    SET status = 'COMPLETED', endedAt = COALESCE(endedAt, updatedAt, startedAt), updatedAt = COALESCE(updatedAt, startedAt)
                    WHERE status IN ('TRACKING', 'PAUSED') 
                    AND id NOT IN (
                        SELECT id FROM tracking_sessions 
                        WHERE status IN ('TRACKING', 'PAUSED') 
                        ORDER BY updatedAt DESC, startedAt DESC 
                        LIMIT 1
                    )
                    """
                )

                // 2. Index unique partiel garantissant au niveau SQLite qu'il ne peut y avoir 
                // qu'une seule ligne active (TRACKING ou PAUSED) à la fois (P1 Intégrité).
                db.execSQL(
                    """
                    CREATE UNIQUE INDEX IF NOT EXISTS index_single_active_session 
                    ON tracking_sessions( (1) ) 
                    WHERE status IN ('TRACKING', 'PAUSED')
                    """
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sperm_test_results` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `date` INTEGER NOT NULL,
                        `concentrationMillionPerMl` REAL,
                        `mobilityPercent` INTEGER,
                        `abstinenceDays` INTEGER,
                        `note` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sperm_test_results_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `date` INTEGER NOT NULL,
                        `concentrationMillionPerMl` REAL,
                        `mobilityPercent` INTEGER,
                        `note` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL
                    )
                    """
                )
                db.execSQL(
                    """
                    INSERT INTO `sperm_test_results_new` (`id`, `date`, `concentrationMillionPerMl`, `mobilityPercent`, `note`, `createdAt`)
                    SELECT `id`, `date`, `concentrationMillionPerMl`, `mobilityPercent`, `note`, `createdAt` FROM `sperm_test_results`
                    """
                )
                db.execSQL("DROP TABLE `sperm_test_results`")
                db.execSQL("ALTER TABLE `sperm_test_results_new` RENAME TO `sperm_test_results`")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracking_sessions ADD COLUMN goalDurationMillis INTEGER NOT NULL DEFAULT 54000000")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "tracker_database"
                )
                .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
