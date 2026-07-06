package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.categorize.MerchantNormalizer
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.MatcherType
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.repository.CategoryRuleRepository

class DefaultCreateRuleFromCorrectionUseCase(
    private val normalizer: MerchantNormalizer,
    private val categoryRuleRepository: CategoryRuleRepository,
    private val defaultPriority: Int = 1000,
) : CreateRuleFromCorrectionUseCase {

    override suspend fun fromCorrection(transaction: Transaction, categoryId: Long): CategoryRule {
        val normalized = normalizer.normalize(transaction.rawDescription)
        val existing = categoryRuleRepository.findMerchantRule(normalized)

        val rule = existing?.copy(categoryId = categoryId)
            ?: CategoryRule(
                matcherType = MatcherType.MERCHANT,
                pattern = normalized,
                categoryId = categoryId,
                priority = defaultPriority,
            )

        val id = categoryRuleRepository.upsert(rule)
        return rule.copy(id = id)
    }
}
