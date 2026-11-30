package com.theodoipin.app.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BatterySampleEntity::class,
        ChargingSessionEntity::class,
        TrackingGapEntity::class,
        DailySummaryEntity::class,
        ScreenSessionEntity::class,
        AppUsageSessionEntity::class,
        AlertHistoryEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(PinDbConverters::class)
abstract class PinDatabase : RoomDatabase() {
    abstract fun batterySampleDao(): BatterySampleDao
    abstract fun chargingSessionDao(): ChargingSessionDao
    abstract fun trackingGapDao(): TrackingGapDao
    abstract fun dailySummaryDao(): DailySummaryDao
    abstract fun screenSessionDao(): ScreenSessionDao
    abstract fun appUsageSessionDao(): AppUsageSessionDao
    abstract fun alertHistoryDao(): AlertHistoryDao

    companion object {
        private const val DB_NAME = "theo_doi_pin.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `screen_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dateKey` TEXT NOT NULL,
                        `startTimeMs` INTEGER NOT NULL,
                        `endTimeMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_screen_sessions_startTimeMs` ON `screen_sessions` (`startTimeMs`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_screen_sessions_dateKey` ON `screen_sessions` (`dateKey`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_usage_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `startTimeMs` INTEGER NOT NULL,
                        `endTimeMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_app_usage_sessions_packageName_startTimeMs` ON `app_usage_sessions` (`packageName`, `startTimeMs`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_app_usage_sessions_startTimeMs_endTimeMs` ON `app_usage_sessions` (`startTimeMs`, `endTimeMs`)"
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `alert_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `type` TEXT NOT NULL,
                        `timestampMs` INTEGER NOT NULL,
                        `measuredValue` REAL NOT NULL,
                        `packageName` TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_alert_history_timestampMs` ON `alert_history` (`timestampMs`)"
                )
            }
        }

        fun create(context: Context): PinDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                PinDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                .build()
        }
    }
}
