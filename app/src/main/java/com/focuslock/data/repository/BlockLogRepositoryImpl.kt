package com.focuslock.data.repository

import com.focuslock.data.local.dao.BlockLogDao
import com.focuslock.domain.model.BlockLog
import com.focuslock.domain.model.BlockType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BlockLogRepositoryImpl @Inject constructor(
    private val blockLogDao: BlockLogDao
) : BlockLogRepository {

    override suspend fun logBlock(blockLog: BlockLog) {
        blockLogDao.insert(blockLog.toEntity())
    }

    override fun getRecentLogs(limit: Int): Flow<List<BlockLog>> =
        blockLogDao.getRecentLogs(limit).map { entities -> entities.map(BlockLog::fromEntity) }

    override fun getLogsInRange(startTime: Long, endTime: Long): Flow<List<BlockLog>> =
        blockLogDao.getLogsInRange(startTime, endTime).map { entities -> entities.map(BlockLog::fromEntity) }

    override fun getLogsByRuleId(ruleId: String, limit: Int): Flow<List<BlockLog>> =
        blockLogDao.getLogsByRuleId(ruleId, limit).map { entities -> entities.map(BlockLog::fromEntity) }

    override fun getLogsByType(type: BlockType, limit: Int): Flow<List<BlockLog>> =
        blockLogDao.getLogsByType(type, limit).map { entities -> entities.map(BlockLog::fromEntity) }

    override suspend fun countToday(): Int = blockLogDao.countToday(getStartOfDay())

    override suspend fun countThisWeek(): Int = blockLogDao.countThisWeek(getStartOfWeek())

    override suspend fun countThisMonth(): Int = blockLogDao.countThisMonth(getStartOfMonth())

    override suspend fun countInRange(startTime: Long, endTime: Long): Int =
        blockLogDao.countInRange(startTime, endTime)

    override suspend fun countTotal(): Int = blockLogDao.countTotal()

    override suspend fun countTodayByType(type: BlockType): Int =
        blockLogDao.countTodayByType(type, getStartOfDay())

    override suspend fun deleteOldLogs(olderThanDays: Int) {
        val cutoff = System.currentTimeMillis() - olderThanDays * 24L * 60 * 60 * 1000
        blockLogDao.deleteOldLogs(cutoff)
    }

    override fun getDailyCounts(lastDays: Int): Flow<List<BlockLogRepository.DailyCount>> {
        val safeDays = lastDays.coerceAtLeast(1)
        val startTime = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -(safeDays - 1))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return blockLogDao.getDailyCounts(startTime).map { rows ->
            rows.map { BlockLogRepository.DailyCount(it.day, it.count) }
        }
    }

    override fun getTopBlockedPackages(startTime: Long, limit: Int): Flow<List<BlockLogRepository.TargetCount>> {
        return blockLogDao.getTopBlockedPackages(startTime, limit).map { rows ->
            rows.map { BlockLogRepository.TargetCount(it.label, it.count) }
        }
    }

    override fun getTopBlockedDomains(startTime: Long, limit: Int): Flow<List<BlockLogRepository.TargetCount>> {
        return blockLogDao.getTopBlockedDomains(startTime, limit).map { rows ->
            rows.map { BlockLogRepository.TargetCount(it.label, it.count) }
        }
    }

    override fun getTypeBreakdown(startTime: Long): Flow<List<BlockLogRepository.TypeCount>> {
        return blockLogDao.getTypeBreakdown(startTime).map { rows ->
            rows.map { BlockLogRepository.TypeCount(it.type, it.count) }
        }
    }

    override fun getHourlyCounts(startTime: Long): Flow<List<BlockLogRepository.HourlyCount>> {
        return blockLogDao.getHourlyCounts(startTime).map { rows ->
            rows.map { BlockLogRepository.HourlyCount(it.hour, it.count) }
        }
    }

    private fun getStartOfDay(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun getStartOfWeek(): Long = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun getStartOfMonth(): Long = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
