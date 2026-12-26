package com.focuslock.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.focuslock.data.local.converters.Converters
import com.focuslock.data.local.dao.BlockLogDao
import com.focuslock.data.local.dao.PendingRuleChangeDao
import com.focuslock.data.local.dao.RuleDao
import com.focuslock.data.local.dao.SettingsDao
import com.focuslock.data.local.entities.BlockLogEntity
import com.focuslock.data.local.entities.PendingRuleChangeEntity
import com.focuslock.data.local.entities.RuleEntity
import com.focuslock.data.local.entities.SettingsEntity

@Database(
    entities = [
        RuleEntity::class,
        BlockLogEntity::class,
        SettingsEntity::class,
        PendingRuleChangeEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun ruleDao(): RuleDao
    abstract fun blockLogDao(): BlockLogDao
    abstract fun settingsDao(): SettingsDao
    abstract fun pendingRuleChangeDao(): PendingRuleChangeDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE rules ADD COLUMN triggerType TEXT NOT NULL DEFAULT 'LOCATION_OR_WIFI'"
                )
                db.execSQL(
                    "ALTER TABLE rules ADD COLUMN blockedKeywords TEXT NOT NULL DEFAULT '[]'"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_rule_changes (
                        id TEXT NOT NULL PRIMARY KEY,
                        ruleId TEXT NOT NULL,
                        changeType TEXT NOT NULL,
                        applyAfter INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        payloadJson TEXT
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE rules ADD COLUMN ruleMode TEXT NOT NULL DEFAULT 'BLOCKLIST'"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context) = androidx.room.Room.databaseBuilder(
            context.applicationContext,
            AppDatabase::class.java,
            "focus_lock.db"
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .fallbackToDestructiveMigration()
            .build()
    }
}