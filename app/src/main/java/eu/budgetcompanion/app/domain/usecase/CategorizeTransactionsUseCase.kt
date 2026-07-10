package eu.budgetcompanion.app.domain.usecase

/**
 * (Re-)applies the current rule set, then the statistical classifier, to every transaction in an
 * account that is not manually categorized — this includes never-categorized transactions as well
 * as ones a previous automatic pass already assigned, so a later, better-trained pass can improve
 * on an earlier automatic guess. Never touches (and never overrides) a transaction the user
 * manually categorized.
 */
interface CategorizeTransactionsUseCase {
    /** @return the number of transactions whose category was set or changed by this call. */
    suspend fun categorizeUncategorized(accountId: Long): Int
}
