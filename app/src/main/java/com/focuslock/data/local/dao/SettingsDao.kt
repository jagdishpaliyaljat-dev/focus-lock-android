package com.focuslock.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.focuslock.data.local.entities.SettingsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SettingsDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(settings: SettingsEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(settings: SettingsEntity): Long

    @Update
    suspend fun update(settings: SettingsEntity): Int

    @Query("SELECT * FROM settings WHERE key = :key")
    fun getSettings(key: String): Flow<SettingsEntity?>

    @Query("SELECT * FROM settings WHERE key = :key")
    suspend fun getSettingsSync(key: String): SettingsEntity?

    @Query("UPDATE settings SET emergencyUnlocksUsedThisMonth = :count, emergencyUnlocksMonth = :month, updatedAt = :updatedAt WHERE key = :key")
    suspend fun updateEmergencyUnlockCount(key: String, count: Int, month: String, updatedAt: Long): Int

    @Query("UPDATE settings SET accountabilityPinHash = :hash, updatedAt = :updatedAt WHERE key = :key")
    suspend fun updatePinHash(key: String, hash: String?, updatedAt: Long): Int

    @Query("UPDATE settings SET unlockWindowStartMinuteOfDay = :start, unlockWindowEndMinuteOfDay = :end, updatedAt = :updatedAt WHERE key = :key")
    suspend fun updateUnlockWindow(key: String, start: Int, end: Int, updatedAt: Long): Int
}