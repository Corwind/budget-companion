package eu.budgetcompanion.app.domain.classify

import eu.budgetcompanion.app.domain.model.Transaction

/**
 * A statistical (non-rule) fallback categorizer, trained from the user's own already-categorized
 * transactions. Retrained fresh on every use (no persisted model) — cheap at personal-finance
 * transaction volumes, and avoids ever acting on a stale model.
 */
interface TransactionClassifier {
    suspend fun train(labeled: List<Transaction>)

    /** @return a predicted categoryId, or null when untrained or not confident enough to guess. */
    fun predict(description: String, merchant: String?): Long?
}
