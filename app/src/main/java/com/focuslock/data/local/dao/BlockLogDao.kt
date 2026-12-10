package com.focuslock.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.focuslock.data.local.entities.BlockLogEntity
import com.focuslock.domain.model.BlockType
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockLogDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(log: BlockLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(logs: List<BlockLogEntity>)

    @Query("SELECT * FROM block_logs ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentLogs(limit: Int): Flow<List<BlockLogEntity>>

    @Query("SELECT * FROM block_logs WHERE timestamp >= :startTime AND timestamp <= :endTime ORDER BY timestamp DESC")
    fun getLogsInRange(startTime: Long, endTime: Long): Flow<List<BlockLogEntity>>

    @Query("SELECT * FROM block_logs WHERE ruleId = :ruleId ORDER BY timestamp DESC LIMIT :limit")
    fun getLogsByRuleId(ruleId: String, limit: Int): Flow<List<BlockLogEntity>>

    @Query("SELECT * FROM block_logs WHERE type = :type ORDER BY timestamp DESC LIMIT :limit")
    fun getLogsByType(type: BlockType, limit: Int): Flow<List<BlockLogEntity>>

    @Query("SELECT COUNT(*) FROM block_logs WHERE timestamp >= :startOfDay")
    suspend fun countToday(startOfDay: Long): Int

    @Query("SELECT COUNT(*) FROM block_logs WHERE timestamp >= :startOfWeek")
    suspend fun countThisWeek(startOfWeek: Long): Int

    @Query("SELECT COUNT(*) FROM block_logs WHERE timestamp >= :startOfMonth")
    suspend fun countThisMonth(startOfMonth: Long): Int

    @Query("SELECT COUNT(*) FROM block_logs WHERE type = :type AND timestamp >= :startOfDay")
    suspend fun countTodayByType(type: BlockType, startOfDay: Long): Int

    @Query("DELETE FROM block_logs WHERE timestamp < :cutoff")
    suspend fun deleteOldLogs(cutoff: Long): Int

    @Query("SELECT strftime('%Y-%m-%d', timestamp/1000, 'unixepoch', 'localtime') as day, COUNT(*) as count " +
            "FROM block_logs WHERE timestamp >= :startTime GROUP BY day ORDER BY day")
    fun getDailyCounts(startTime: Long): Flow<List<DailyCount>>

    data class DailyCount(val day: String, val count: Int)
}
