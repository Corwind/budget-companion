package eu.budgetcompanion.app.data.seed

import eu.budgetcompanion.app.domain.model.Category

/**
 * Starter EUR category set inserted by [eu.budgetcompanion.app.domain.usecase.SeedDefaultsUseCase]
 * on first run.
 */
object SeedCategories {
    val categories: List<Category> = listOf(
        Category(name = "Rent/Mortgage", color = "#E57373"),
        Category(name = "Groceries", color = "#81C784"),
        Category(name = "Utilities", color = "#64B5F6"),
        Category(name = "Transport", color = "#FFB74D"),
        Category(name = "Health/Pharmacy", color = "#BA68C8"),
        Category(name = "Insurance", color = "#4DB6AC"),
        Category(name = "Telecom", color = "#7986CB"),
        Category(name = "Subscriptions", color = "#F06292"),
        Category(name = "Dining", color = "#FF8A65"),
        Category(name = "Leisure", color = "#A1887F"),
        Category(name = "Savings", color = "#4DD0E1"),
        Category(name = "Income/Salary", color = "#9CCC65"),
    )
}
