package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.categorize.CategoryRuleEngine
import eu.budgetcompanion.app.domain.categorize.MerchantNormalizer
import eu.budgetcompanion.app.domain.classify.NeedsWantsClassifier
import eu.budgetcompanion.app.domain.classify.TransactionClassifier
import eu.budgetcompanion.app.domain.repository.CategoryRuleRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository

/**
 * Rules win when they match (explicit, cheap user intent); the statistical [classifier] is a
 * fallback for anything a rule doesn't catch — and needs its own training data, so it naturally
 * contributes nothing until the user has categorized enough transactions to bootstrap it.
 *
 * Needs/wants has no rule-engine equivalent (manual-only), so [needsWantsClassifier] is the sole
 * automatic source of that tag; it may re-predict and overwrite a previous automatic guess, but
 * never touches a transaction whose tag was manually set by the user
 * ([eu.budgetcompanion.app.domain.model.Transaction.needsWantsManuallySet]).
 */
class DefaultCategorizeTransactionsUseCase(
    private val normalizer: MerchantNormalizer,
    private val engine: CategoryRuleEngine,
    private val categoryRuleRepository: CategoryRuleRepository,
    private val transactionRepository: TransactionRepository,
    private val classifier: TransactionClassifier,
    private val needsWantsClassifier: NeedsWantsClassifier,
) : CategorizeTransactionsUseCase {

    override suspend fun categorizeUncategorized(accountId: Long): Int {
        val rules = categoryRuleRepository.getAllOrderedByPriority()
        classifier.train(transactionRepository.getAllCategorized())
        needsWantsClassifier.train(transactionRepository.getAllNeedsWantsTagged())

        var count = 0
        transactionRepository.getUncategorized(accountId).forEach { transaction ->
            val normalized = normalizer.normalize(transaction.rawDescription)
            val ruleMatch = if (rules.isNotEmpty()) engine.categorize(normalized, transaction.rawDescription, rules) else null
            val categoryId = ruleMatch ?: classifier.predict(transaction.rawDescription, normalized)
            if (categoryId != null) {
                transactionRepository.updateCategorization(transaction.id, categoryId, normalized)
                count++
            }

            if (!transaction.needsWantsManuallySet) {
                val predictedTag = needsWantsClassifier.predict(transaction.rawDescription, normalized)
                if (predictedTag != null) {
                    transactionRepository.setNeedsWantsTag(transaction.id, predictedTag, manuallySet = false)
                }
            }
        }
        return count
    }
}
