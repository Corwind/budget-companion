package eu.budgetcompanion.app.domain.usecase

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.MatcherType
import kotlinx.coroutines.test.runTest
import org.junit.Test

class DefaultCreateRuleFromCorrectionUseCaseTest {

    @Test
    fun fromCorrection_whenNoExistingMerchantRule_insertsNewMerchantRule() = runTest {
        val ruleRepo = FakeCategoryRuleRepository()
        val useCase = DefaultCreateRuleFromCorrectionUseCase(FakeNormalizer(), ruleRepo)

        val rule = useCase.fromCorrection(tx(" carrefour "), categoryId = 5L)

        assertThat(rule.matcherType).isEqualTo(MatcherType.MERCHANT)
        assertThat(rule.pattern).isEqualTo("CARREFOUR")
        assertThat(rule.categoryId).isEqualTo(5L)
        assertThat(rule.priority).isEqualTo(1000)
        assertThat(rule.enabled).isTrue()
        assertThat(rule.id).isNotEqualTo(0L)
        assertThat(ruleRepo.upserted).hasSize(1)
    }

    @Test
    fun fromCorrection_whenExistingMerchantRule_updatesCategoryWithoutDuplicating() = runTest {
        val existing = CategoryRule(
            id = 42L,
            matcherType = MatcherType.MERCHANT,
            pattern = "CARREFOUR",
            categoryId = 1L,
            priority = 1000,
        )
        val ruleRepo = FakeCategoryRuleRepository(existingMerchantRules = mutableMapOf("CARREFOUR" to existing))
        val useCase = DefaultCreateRuleFromCorrectionUseCase(FakeNormalizer(), ruleRepo)

        val rule = useCase.fromCorrection(tx(" carrefour "), categoryId = 9L)

        assertThat(rule.id).isEqualTo(42L)
        assertThat(rule.categoryId).isEqualTo(9L)
        assertThat(ruleRepo.upserted).hasSize(1)
        assertThat(ruleRepo.upserted.single().id).isEqualTo(42L)
    }

    @Test
    fun fromCorrection_usesInjectedDefaultPriority() = runTest {
        val ruleRepo = FakeCategoryRuleRepository()
        val useCase = DefaultCreateRuleFromCorrectionUseCase(
            FakeNormalizer(), ruleRepo, defaultPriority = 500,
        )

        val rule = useCase.fromCorrection(tx("spotify"), categoryId = 3L)

        assertThat(rule.priority).isEqualTo(500)
    }
}
