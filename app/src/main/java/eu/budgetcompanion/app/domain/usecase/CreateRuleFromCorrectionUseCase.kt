package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.Transaction

/**
 * Learn-from-correction: when the user manually assigns a category to a transaction, create (or
 * update) a MERCHANT rule keyed on that transaction's normalized merchant so similar future
 * transactions auto-categorize the same way. If a MERCHANT rule for the same merchant already
 * exists, its category is updated instead of adding a duplicate.
 */
interface CreateRuleFromCorrectionUseCase {
    suspend fun fromCorrection(transaction: Transaction, categoryId: Long): CategoryRule
}
