package eu.budgetcompanion.app.data.seed

import eu.budgetcompanion.app.domain.model.MatcherType

/**
 * A starter rule, referencing its target category by name (resolved to an id once the seed
 * categories have been inserted).
 */
data class SeedRule(
    val matcherType: MatcherType,
    val pattern: String,
    val categoryName: String,
    val priority: Int,
)

/**
 * Starter KEYWORD rules for common French/EU merchants, inserted alongside [SeedCategories] by
 * [eu.budgetcompanion.app.domain.usecase.SeedDefaultsUseCase]. Given a low priority so that
 * user-correction rules (created with a higher priority) always win.
 */
object SeedCategoryRules {
    private const val SEED_PRIORITY = 100

    val rules: List<SeedRule> = listOf(
        SeedRule(MatcherType.KEYWORD, "NETFLIX", "Subscriptions", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "SPOTIFY", "Subscriptions", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "DISNEY", "Subscriptions", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "CARREFOUR", "Groceries", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "LECLERC", "Groceries", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "AUCHAN", "Groceries", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "LIDL", "Groceries", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "MONOPRIX", "Groceries", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "SNCF", "Transport", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "UBER", "Transport", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "RATP", "Transport", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "TOTAL", "Transport", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "EDF", "Utilities", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "ENGIE", "Utilities", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "FREE", "Telecom", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "ORANGE", "Telecom", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "SFR", "Telecom", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "BOUYGUES", "Telecom", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "PHARMACIE", "Health/Pharmacy", SEED_PRIORITY),
        SeedRule(MatcherType.KEYWORD, "SALAIRE", "Income/Salary", SEED_PRIORITY),
    )
}
