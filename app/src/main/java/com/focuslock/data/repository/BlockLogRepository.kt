package com.focuslock.data.repository

import com.focuslock.domain.model.BlockLog
import com.focuslock.domain.model.BlockType
import kotlinx.coroutines.flow.Flow

interface BlockLogRepository {
    suspend fun logBlock(blockLog: BlockLog)
    fun getRecentLogs(limit: Int): Flow<List<BlockLog>>
    fun getLogsInRange(startTime: Long, endTime: Long): Flow<List<BlockLog>>
    fun getLogsByRuleId(ruleId: String, limit: Int): Flow<List<BlockLog>>
    fun getLogsByType(type: BlockType, limit: Int): Flow<List<BlockLog>>
    suspend fun countToday(): Int
    suspend fun countThisWeek(): Int
    suspend fun countThisMonth(): Int
    suspend fun countInRange(startTime: Long, endTime: Long): Int
    suspend fun countTotal(): Int
    suspend fun countTodayByType(type: BlockType): Int
    suspend fun deleteOldLogs(olderThanDays: Int)
    fun getDailyCounts(lastDays: Int): Flow<List<DailyCount>>
    fun getTopBlockedPackages(startTime: Long, limit: Int): Flow<List<TargetCount>>
    fun getTopBlockedDomains(startTime: Long, limit: Int): Flow<List<TargetCount>>
    fun getTypeBreakdown(startTime: Long): Flow<List<TypeCount>>
    fun getHourlyCounts(startTime: Long): Flow<List<HourlyCount>>

    data class DailyCount(val day: String, val count: Int)
    data class TargetCount(val label: String, val count: Int)
    data class TypeCount(val type: BlockType, val count: Int)
    data class HourlyCount(val hour: Int, val count: Int)
}
