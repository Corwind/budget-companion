package eu.budgetcompanion.app.data.seed

import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.CategoryType

/**
 * Starter EUR category set inserted by [eu.budgetcompanion.app.domain.usecase.SeedDefaultsUseCase]
 * on first run.
 */
object SeedCategories {
    val categories: List<Category> = listOf(
        Category(name = "Rent/Mortgage", type = CategoryType.NECESSARY),
        Category(name = "Groceries", type = CategoryType.NECESSARY),
        Category(name = "Utilities", type = CategoryType.NECESSARY),
        Category(name = "Transport", type = CategoryType.NECESSARY),
        Category(name = "Health/Pharmacy", type = CategoryType.NECESSARY),
        Category(name = "Insurance", type = CategoryType.NECESSARY),
        Category(name = "Telecom", type = CategoryType.NECESSARY),
        Category(name = "Subscriptions", type = CategoryType.UNNECESSARY),
        Category(name = "Dining", type = CategoryType.UNNECESSARY),
        Category(name = "Leisure", type = CategoryType.UNNECESSARY),
        Category(name = "Savings", type = CategoryType.SAVINGS),
        Category(name = "Income/Salary", type = CategoryType.INCOME),
    )
}
