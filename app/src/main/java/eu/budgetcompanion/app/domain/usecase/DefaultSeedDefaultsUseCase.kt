package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.data.seed.SeedCategories
import eu.budgetcompanion.app.data.seed.SeedCategoryRules
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.CategoryRuleRepository

class DefaultSeedDefaultsUseCase(
    private val categoryRepository: CategoryRepository,
    private val categoryRuleRepository: CategoryRuleRepository,
) : SeedDefaultsUseCase {

    override suspend fun seedIfEmpty(): Boolean {
        if (categoryRepository.count() > 0) return false

        val idByName = SeedCategories.categories.associate { category ->
            category.name to categoryRepository.upsert(category)
        }

        SeedCategoryRules.rules.forEach { rule ->
            val categoryId = idByName[rule.categoryName] ?: return@forEach
            categoryRuleRepository.upsert(
                CategoryRule(
                    matcherType = rule.matcherType,
                    pattern = rule.pattern,
                    categoryId = categoryId,
                    priority = rule.priority,
                ),
            )
        }

        return true
    }
}
