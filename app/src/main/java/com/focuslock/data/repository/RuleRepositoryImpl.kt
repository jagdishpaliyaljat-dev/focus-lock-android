package com.focuslock.data.repository

import com.focuslock.data.local.dao.RuleDao
import com.focuslock.data.local.entities.RuleEntity
import com.focuslock.domain.model.Rule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RuleRepositoryImpl @Inject constructor(
    private val ruleDao: RuleDao
) : RuleRepository {

    override fun getAllRules(): Flow<List<Rule>> = ruleDao.getAllRules()
        .map { entities -> entities.map(Rule::fromEntity) }

    override fun getEnabledRules(): Flow<List<Rule>> = ruleDao.getEnabledRules()
        .map { entities -> entities.map(Rule::fromEntity) }

    override suspend fun getEnabledRulesSync(): List<Rule> = ruleDao.getEnabledRulesSync().map(Rule::fromEntity)

    override suspend fun getRuleById(id: String): Rule? = ruleDao.getById(id)?.let(Rule::fromEntity)

    override suspend fun saveRule(rule: Rule) {
        ruleDao.insert(rule.toEntity())
    }

    override suspend fun deleteRule(id: String) {
        ruleDao.deleteById(id)
    }

    override suspend fun setRuleEnabled(id: String, enabled: Boolean) {
        ruleDao.setEnabled(id, enabled, System.currentTimeMillis())
    }

    override suspend fun setRuleWeakened(id: String) {
        ruleDao.setWeakenedAt(id, System.currentTimeMillis(), System.currentTimeMillis())
    }
}