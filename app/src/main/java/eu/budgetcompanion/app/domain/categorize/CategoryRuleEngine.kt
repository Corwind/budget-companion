package eu.budgetcompanion.app.domain.categorize

import eu.budgetcompanion.app.domain.model.CategoryRule

/**
 * Resolves the category for a transaction by matching it against [CategoryRule]s. Rules are
 * evaluated highest-priority first (ties broken deterministically); the first enabled rule that
 * matches wins. Returns the matched rule's categoryId, or null if nothing matches.
 */
interface CategoryRuleEngine {
    fun categorize(
        normalizedMerchant: String,
        rawDescription: String,
        rules: List<CategoryRule>,
    ): Long?
}
