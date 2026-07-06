package eu.budgetcompanion.app.domain.usecase

/**
 * Applies the current rule set to an account's uncategorized transactions, assigning a category
 * (and backfilling the normalized merchant) wherever a rule matches.
 */
interface CategorizeTransactionsUseCase {
    /** @return the number of transactions newly categorized. */
    suspend fun categorizeUncategorized(accountId: Long): Int
}
