package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.categorize.CategoryRuleEngine
import eu.budgetcompanion.app.domain.categorize.MerchantNormalizer
import eu.budgetcompanion.app.domain.repository.CategoryRuleRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository

class DefaultCategorizeTransactionsUseCase(
    private val normalizer: MerchantNormalizer,
    private val engine: CategoryRuleEngine,
    private val categoryRuleRepository: CategoryRuleRepository,
    private val transactionRepository: TransactionRepository,
) : CategorizeTransactionsUseCase {

    override suspend fun categorizeUncategorized(accountId: Long): Int {
        val rules = categoryRuleRepository.getAllOrderedByPriority()
        if (rules.isEmpty()) return 0

        var count = 0
        transactionRepository.getUncategorized(accountId).forEach { transaction ->
            val normalized = normalizer.normalize(transaction.rawDescription)
            val categoryId = engine.categorize(normalized, transaction.rawDescription, rules)
            if (categoryId != null) {
                transactionRepository.updateCategorization(transaction.id, categoryId, normalized)
                count++
            }
        }
        return count
    }
}
