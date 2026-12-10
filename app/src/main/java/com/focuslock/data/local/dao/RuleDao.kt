package com.focuslock.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.focuslock.data.local.entities.RuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<RuleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: RuleEntity): Long

    @Update
    suspend fun update(rule: RuleEntity): Int

    @Query("DELETE FROM rules WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("SELECT * FROM rules WHERE id = :id")
    suspend fun getById(id: String): RuleEntity?

    @Query("SELECT * FROM rules WHERE isEnabled = 1 ORDER BY createdAt DESC")
    fun getEnabledRules(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules ORDER BY createdAt DESC")
    fun getAllRules(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules WHERE isEnabled = 1")
    suspend fun getEnabledRulesSync(): List<RuleEntity>

    @Query("SELECT COUNT(*) FROM rules WHERE isEnabled = 1")
    suspend fun countEnabledRules(): Int

    @Query("UPDATE rules SET isEnabled = :enabled, updatedAt = :updatedAt, version = version + 1 WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean, updatedAt: Long): Int

    @Query("UPDATE rules SET weakenedAt = :weakenedAt, updatedAt = :updatedAt, version = version + 1 WHERE id = :id")
    suspend fun setWeakenedAt(id: String, weakenedAt: Long, updatedAt: Long): Int
}