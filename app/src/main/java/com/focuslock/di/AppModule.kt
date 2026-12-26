package com.focuslock.di

import android.content.Context
import androidx.room.Room
import com.focuslock.data.local.AppDatabase
import com.focuslock.data.local.dao.BlockLogDao
import com.focuslock.data.local.dao.PendingRuleChangeDao
import com.focuslock.data.local.dao.RuleDao
import com.focuslock.data.local.dao.SettingsDao
import com.focuslock.data.repository.BlockLogRepository
import com.focuslock.data.repository.BlockLogRepositoryImpl
import com.focuslock.data.repository.RuleRepository
import com.focuslock.data.repository.RuleRepositoryImpl
import com.focuslock.data.repository.SettingsRepository
import com.focuslock.data.repository.SettingsRepositoryImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "focus_lock.db"
        )
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    @Singleton
    fun provideRuleDao(database: AppDatabase): RuleDao = database.ruleDao()

    @Provides
    @Singleton
    fun provideBlockLogDao(database: AppDatabase): BlockLogDao = database.blockLogDao()

    @Provides
    @Singleton
    fun provideSettingsDao(database: AppDatabase): SettingsDao = database.settingsDao()

    @Provides
    @Singleton
    fun providePendingRuleChangeDao(database: AppDatabase): PendingRuleChangeDao =
        database.pendingRuleChangeDao()

    @Provides
    @Singleton
    fun provideRuleRepository(ruleDao: RuleDao): RuleRepository = RuleRepositoryImpl(ruleDao)

    @Provides
    @Singleton
    fun provideBlockLogRepository(blockLogDao: BlockLogDao): BlockLogRepository = BlockLogRepositoryImpl(blockLogDao)

    @Provides
    @Singleton
    fun provideSettingsRepository(settingsDao: SettingsDao): SettingsRepository = SettingsRepositoryImpl(settingsDao)
}
