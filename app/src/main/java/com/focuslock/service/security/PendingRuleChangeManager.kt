package com.focuslock.service.security

import com.focuslock.data.local.dao.PendingRuleChangeDao
import com.focuslock.data.local.entities.PendingRuleChangeEntity
import com.focuslock.data.repository.RuleRepository
import com.focuslock.domain.model.Rule
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists and enforces the 24-hour cooling-off delay for rule weakening, disabling, or deletion.
 * Changes are stored in `pending_rule_changes` and only applied once `applyAfter <= now`.
 */
@Singleton
class PendingRuleChangeManager @Inject constructor(
    private val pendingDao: PendingRuleChangeDao,
    private val ruleRepository: RuleRepository
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun observeAll(): Flow<List<PendingRuleChangeEntity>> = pendingDao.getAllPending()

    suspend fun scheduleDisable(ruleId: String, nowMs: Long = System.currentTimeMillis()): Long {
        val applyAfter = nowMs + PolicyGuard.weakeningDelayMs()
        pendingDao.deleteForRule(ruleId)
        pendingDao.insert(
            PendingRuleChangeEntity(
                ruleId = ruleId,
                changeType = TYPE_DISABLE,
                applyAfter = applyAfter,
                createdAt = nowMs
            )
        )
        ruleRepository.setRuleWeakened(ruleId)
        return applyAfter
    }

    suspend fun scheduleDelete(ruleId: String, nowMs: Long = System.currentTimeMillis()): Long {
        val applyAfter = nowMs + PolicyGuard.weakeningDelayMs()
        pendingDao.deleteForRule(ruleId)
        pendingDao.insert(
            PendingRuleChangeEntity(
                ruleId = ruleId,
                changeType = TYPE_DELETE,
                applyAfter = applyAfter,
                createdAt = nowMs
            )
        )
        ruleRepository.setRuleWeakened(ruleId)
        return applyAfter
    }

    suspend fun scheduleWeaken(updatedRule: Rule, nowMs: Long = System.currentTimeMillis()): Long {
        val applyAfter = nowMs + PolicyGuard.weakeningDelayMs()
        pendingDao.deleteForRule(updatedRule.id)
        pendingDao.insert(
            PendingRuleChangeEntity(
                ruleId = updatedRule.id,
                changeType = TYPE_WEAKEN,
                applyAfter = applyAfter,
                createdAt = nowMs,
                payloadJson = json.encodeToString(updatedRule)
            )
        )
        ruleRepository.setRuleWeakened(updatedRule.id)
        return applyAfter
    }

    suspend fun cancelForRule(ruleId: String) {
        pendingDao.deleteForRule(ruleId)
    }

    /** Applies all matured pending changes and returns how many were applied. */
    suspend fun applyDueChanges(nowMs: Long = System.currentTimeMillis()): Int {
        val due = runCatching { pendingDao.getDueChanges(nowMs) }.getOrDefault(emptyList())
        var applied = 0
        for (change in due) {
            runCatching {
                when (change.changeType) {
                    TYPE_DISABLE -> {
                        ruleRepository.setRuleEnabled(change.ruleId, false)
                        Timber.i("Applied delayed DISABLE for rule ${change.ruleId}")
                    }
                    TYPE_DELETE -> {
                        ruleRepository.deleteRule(change.ruleId)
                        Timber.i("Applied delayed DELETE for rule ${change.ruleId}")
                    }
                    TYPE_WEAKEN -> {
                        val payload = change.payloadJson
                        if (!payload.isNullOrBlank()) {
                            val updated = json.decodeFromString<Rule>(payload)
                                .copy(weakenedAt = null, updatedAt = nowMs)
                            ruleRepository.saveRule(updated)
                            Timber.i("Applied delayed WEAKEN for rule ${change.ruleId}")
                        }
                    }
                }
                pendingDao.deleteById(change.id)
                applied++
            }.onFailure { Timber.e(it, "Failed to apply pending rule change ${change.id}") }
        }
        return applied
    }

    companion object {
        const val TYPE_DISABLE = "DISABLE"
        const val TYPE_DELETE = "DELETE"
        const val TYPE_WEAKEN = "WEAKEN"
    }
}
