package eu.budgetcompanion.app.domain.usecase

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.MatcherType
import kotlinx.coroutines.test.runTest
import org.junit.Test

private val SOME_RULE = CategoryRule(
    id = 1,
    matcherType = MatcherType.KEYWORD,
    pattern = "X",
    categoryId = 1,
    priority = 100,
)

class DefaultCategorizeTransactionsUseCaseTest {

    @Test
    fun categorizeUncategorized_whenNoRules_returnsZeroWithoutFetchingTransactions() = runTest {
        val txRepo = FakeTransactionRepository(uncategorized = listOf(tx(1, "a")))
        val useCase = DefaultCategorizeTransactionsUseCase(
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(rules = emptyList()), txRepo,
        )

        val count = useCase.categorizeUncategorized(accountId = 1L)

        assertThat(count).isEqualTo(0)
        assertThat(txRepo.updates).isEmpty()
    }

    @Test
    fun categorizeUncategorized_countsOnlyMatchedAndUpdatesWithNormalizedMerchant() = runTest {
        val matched = tx(1, " carrefour ")
        val unmatched = tx(2, "unknown")
        val txRepo = FakeTransactionRepository(uncategorized = listOf(matched, unmatched))
        val engine = FakeCategoryRuleEngine(matches = mapOf("CARREFOUR" to 5L))
        val useCase = DefaultCategorizeTransactionsUseCase(
            FakeNormalizer(), engine, FakeCategoryRuleRepository(rules = listOf(SOME_RULE)), txRepo,
        )

        val count = useCase.categorizeUncategorized(accountId = 1L)

        assertThat(count).isEqualTo(1)
        assertThat(txRepo.updates).containsExactly(Triple(1L, 5L, "CARREFOUR"))
        assertThat(engine.calls).containsExactly(
            "CARREFOUR" to " carrefour ",
            "UNKNOWN" to "unknown",
        )
    }

    @Test
    fun categorizeUncategorized_whenNoTransactionsUncategorized_returnsZero() = runTest {
        val txRepo = FakeTransactionRepository(uncategorized = emptyList())
        val useCase = DefaultCategorizeTransactionsUseCase(
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(rules = listOf(SOME_RULE)), txRepo,
        )

        val count = useCase.categorizeUncategorized(accountId = 1L)

        assertThat(count).isEqualTo(0)
        assertThat(txRepo.updates).isEmpty()
    }
}
