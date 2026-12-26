package com.focuslock.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.focuslock.data.local.entities.PendingRuleChangeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingRuleChangeDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(change: PendingRuleChangeEntity)

    @Query("SELECT * FROM pending_rule_changes ORDER BY applyAfter ASC")
    fun getAllPending(): Flow<List<PendingRuleChangeEntity>>

    @Query("SELECT * FROM pending_rule_changes WHERE applyAfter <= :nowMs ORDER BY applyAfter ASC")
    suspend fun getDueChanges(nowMs: Long): List<PendingRuleChangeEntity>

    @Query("SELECT * FROM pending_rule_changes WHERE ruleId = :ruleId")
    suspend fun getForRule(ruleId: String): List<PendingRuleChangeEntity>

    @Query("DELETE FROM pending_rule_changes WHERE ruleId = :ruleId")
    suspend fun deleteForRule(ruleId: String)

    @Query("DELETE FROM pending_rule_changes WHERE id = :id")
    suspend fun deleteById(id: String)
}
