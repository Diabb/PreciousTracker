package com.diabb.precioustracker.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        WearSessionEntity::class,
        WearSegmentEntity::class,
        SpermTestEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class PreciousDatabase : RoomDatabase() {
    abstract fun sessionDao(): WearSessionDao
    abstract fun spermTestDao(): SpermTestDao

    companion object {
        private const val DATABASE_NAME = "precious_v2.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sperm_tests ADD COLUMN abstinenceDays INTEGER")
            }
        }

        fun create(context: Context): PreciousDatabase = Room.databaseBuilder(
            context.applicationContext,
            PreciousDatabase::class.java,
            DATABASE_NAME,
        )
            .addMigrations(MIGRATION_1_2)
            .addCallback(singleActiveSessionCallback())
            .build()

        fun createInMemory(context: Context): PreciousDatabase = Room.inMemoryDatabaseBuilder(
            context.applicationContext,
            PreciousDatabase::class.java,
        )
            .allowMainThreadQueries()
            .addCallback(singleActiveSessionCallback())
            .build()

        private fun singleActiveSessionCallback() = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                // Enforce single-active-session at SQLite level; any future Migration recreating wear_sessions must recreate both triggers.
                db.execSQL(
                    """
                    CREATE TRIGGER IF NOT EXISTS enforce_single_active_session_insert
                    BEFORE INSERT ON wear_sessions
                    WHEN NEW.state IN ('ACTIVE', 'PAUSED')
                    BEGIN
                        SELECT RAISE(ABORT, 'Only one active or paused session allowed')
                        WHERE EXISTS (
                            SELECT 1 FROM wear_sessions WHERE state IN ('ACTIVE', 'PAUSED')
                        );
                    END
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TRIGGER IF NOT EXISTS enforce_single_active_session_update
                    BEFORE UPDATE ON wear_sessions
                    WHEN NEW.state IN ('ACTIVE', 'PAUSED')
                    BEGIN
                        SELECT RAISE(ABORT, 'Only one active or paused session allowed')
                        WHERE EXISTS (
                            SELECT 1 FROM wear_sessions
                            WHERE state IN ('ACTIVE', 'PAUSED') AND id != NEW.id
                        );
                    END
                    """.trimIndent(),
                )
            }
        }
    }
}
