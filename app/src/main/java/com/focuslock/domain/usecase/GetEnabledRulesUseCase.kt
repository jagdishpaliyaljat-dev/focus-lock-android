package com.focuslock.domain.usecase

import com.focuslock.data.repository.RuleRepository
import com.focuslock.domain.model.Rule
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetEnabledRulesUseCase @Inject constructor(
    private val ruleRepository: RuleRepository
) {
    operator fun invoke(): Flow<List<Rule>> = ruleRepository.getEnabledRules()
}