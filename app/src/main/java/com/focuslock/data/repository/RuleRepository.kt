package com.focuslock.data.repository

import com.focuslock.domain.model.Rule
import kotlinx.coroutines.flow.Flow

interface RuleRepository {
    fun getAllRules(): Flow<List<Rule>>
    fun getEnabledRules(): Flow<List<Rule>>
    suspend fun getEnabledRulesSync(): List<Rule>
    suspend fun getRuleById(id: String): Rule?
    suspend fun saveRule(rule: Rule)
    suspend fun deleteRule(id: String)
    suspend fun setRuleEnabled(id: String, enabled: Boolean)
    suspend fun setRuleWeakened(id: String)
}