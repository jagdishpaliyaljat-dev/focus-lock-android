package com.focuslock.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.focuslock.data.local.converters.Converters
import com.focuslock.data.local.dao.BlockLogDao
import com.focuslock.data.local.dao.RuleDao
import com.focuslock.data.local.dao.SettingsDao
import com.focuslock.data.local.entities.BlockLogEntity
import com.focuslock.data.local.entities.RuleEntity
import com.focuslock.data.local.entities.SettingsEntity

@Database(
    entities = [
        RuleEntity::class,
        BlockLogEntity::class,
        SettingsEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun ruleDao(): RuleDao
    abstract fun blockLogDao(): BlockLogDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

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
            .fallbackToDestructiveMigration()
            .build()
    }
}