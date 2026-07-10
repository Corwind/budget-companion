package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.categorize.CategoryRuleEngine
import eu.budgetcompanion.app.domain.categorize.MerchantNormalizer
import eu.budgetcompanion.app.domain.classify.TransactionClassifier
import eu.budgetcompanion.app.domain.repository.CategoryRuleRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository

/**
 * Rules win when they match (explicit, cheap user intent); the statistical [classifier] is a
 * fallback for anything a rule doesn't catch — and needs its own training data, so it naturally
 * contributes nothing until the user has categorized enough transactions to bootstrap it.
 */
class DefaultCategorizeTransactionsUseCase(
    private val normalizer: MerchantNormalizer,
    private val engine: CategoryRuleEngine,
    private val categoryRuleRepository: CategoryRuleRepository,
    private val transactionRepository: TransactionRepository,
    private val classifier: TransactionClassifier,
) : CategorizeTransactionsUseCase {

    override suspend fun categorizeUncategorized(accountId: Long): Int {
        val rules = categoryRuleRepository.getAllOrderedByPriority()
        classifier.train(transactionRepository.getAllCategorized())

        var count = 0
        transactionRepository.getUncategorized(accountId).forEach { transaction ->
            val normalized = normalizer.normalize(transaction.rawDescription)
            val ruleMatch = if (rules.isNotEmpty()) engine.categorize(normalized, transaction.rawDescription, rules) else null
            val categoryId = ruleMatch ?: classifier.predict(transaction.rawDescription, normalized)
            if (categoryId != null) {
                transactionRepository.updateCategorization(transaction.id, categoryId, normalized)
                count++
            }
        }
        return count
    }
}
