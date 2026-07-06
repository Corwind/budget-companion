package eu.budgetcompanion.app.domain.usecase

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.seed.SeedCategories
import eu.budgetcompanion.app.data.seed.SeedCategoryRules
import kotlinx.coroutines.test.runTest
import org.junit.Test

class DefaultSeedDefaultsUseCaseTest {

    @Test
    fun seedIfEmpty_whenNoCategories_insertsAllCategoriesAndRulesResolvingIds() = runTest {
        val categoryRepo = FakeCategoryRepository(initialCount = 0)
        val ruleRepo = FakeCategoryRuleRepository(
            nextId = 1L, sortByPriorityDescending = true, assignIdIgnoringExisting = true,
        )
        val useCase = DefaultSeedDefaultsUseCase(categoryRepo, ruleRepo)

        val result = useCase.seedIfEmpty()

        assertThat(result).isTrue()
        assertThat(categoryRepo.upserted.map { it.name })
            .containsExactlyElementsIn(SeedCategories.categories.map { it.name })
        assertThat(ruleRepo.upserted).hasSize(SeedCategoryRules.rules.size)

        val idByName = categoryRepo.upserted.associate { it.name to it.id }
        ruleRepo.upserted.forEach { rule ->
            val seedRule = SeedCategoryRules.rules.first { it.pattern == rule.pattern }
            assertThat(rule.categoryId).isEqualTo(idByName.getValue(seedRule.categoryName))
            assertThat(rule.matcherType).isEqualTo(seedRule.matcherType)
            assertThat(rule.priority).isEqualTo(seedRule.priority)
        }
    }

    @Test
    fun seedIfEmpty_whenCategoriesAlreadyExist_isNoOp() = runTest {
        val categoryRepo = FakeCategoryRepository(initialCount = 1)
        val ruleRepo = FakeCategoryRuleRepository()
        val useCase = DefaultSeedDefaultsUseCase(categoryRepo, ruleRepo)

        val result = useCase.seedIfEmpty()

        assertThat(result).isFalse()
        assertThat(categoryRepo.upserted).isEmpty()
        assertThat(ruleRepo.upserted).isEmpty()
    }
}
