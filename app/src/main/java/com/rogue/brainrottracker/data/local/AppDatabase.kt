package com.rogue.brainrottracker.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [UsageEntity::class, SessionEntity::class], version = 3, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {

    abstract fun usageDao(): UsageDao
    abstract fun sessionDao(): SessionDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `platform` TEXT NOT NULL,
                        `startTime` INTEGER NOT NULL,
                        `endTime` INTEGER,
                        `swipeCount` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Rebuild usage_stats deduplicating any duplicate (date, platform) rows from v2 races
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `usage_stats_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `date` TEXT NOT NULL,
                        `platform` TEXT NOT NULL,
                        `count` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL DEFAULT 0,
                        `trackingSource` TEXT NOT NULL DEFAULT 'ACCESSIBILITY'
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `usage_stats_new` (`date`, `platform`, `count`, `durationMs`, `trackingSource`)
                    SELECT `date`, `platform`, SUM(`count`), 0, 'ACCESSIBILITY'
                    FROM `usage_stats`
                    GROUP BY `date`, `platform`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `usage_stats`")
                db.execSQL("ALTER TABLE `usage_stats_new` RENAME TO `usage_stats`")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_usage_stats_date_platform` ON `usage_stats` (`date`, `platform`)"
                )

                // 2. Extend sessions with source, durationMs (backfilled safely), and startTime index
                db.execSQL(
                    "ALTER TABLE `sessions` ADD COLUMN `source` TEXT NOT NULL DEFAULT 'ACCESSIBILITY'"
                )
                db.execSQL(
                    "ALTER TABLE `sessions` ADD COLUMN `durationMs` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    UPDATE `sessions`
                    SET `durationMs` = CASE
                        WHEN `endTime` IS NOT NULL AND `endTime` >= `startTime` THEN `endTime` - `startTime`
                        ELSE 0
                    END
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sessions_startTime` ON `sessions` (`startTime`)"
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "brainrot_database"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
