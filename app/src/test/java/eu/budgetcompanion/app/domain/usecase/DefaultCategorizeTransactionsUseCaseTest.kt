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
    fun categorizeUncategorized_whenNoRulesAndNoClassifierMatch_returnsZero() = runTest {
        val txRepo = FakeTransactionRepository(uncategorized = listOf(tx(1, "a")))
        val useCase = DefaultCategorizeTransactionsUseCase(
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(rules = emptyList()), txRepo,
            FakeTransactionClassifier(),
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
            FakeTransactionClassifier(),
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
            FakeTransactionClassifier(),
        )

        val count = useCase.categorizeUncategorized(accountId = 1L)

        assertThat(count).isEqualTo(0)
        assertThat(txRepo.updates).isEmpty()
    }

    @Test
    fun categorizeUncategorized_rulesWinOverAConflictingClassifierPrediction() = runTest {
        val unmatchedByRule = tx(1, "unknown")
        val txRepo = FakeTransactionRepository(uncategorized = listOf(unmatchedByRule))
        val engine = FakeCategoryRuleEngine(matches = mapOf("UNKNOWN" to 5L))
        val classifier = FakeTransactionClassifier(predictions = mapOf("unknown" to 99L))
        val useCase = DefaultCategorizeTransactionsUseCase(
            FakeNormalizer(), engine, FakeCategoryRuleRepository(rules = listOf(SOME_RULE)), txRepo, classifier,
        )

        useCase.categorizeUncategorized(accountId = 1L)

        assertThat(txRepo.updates).containsExactly(Triple(1L, 5L, "UNKNOWN"))
    }

    @Test
    fun categorizeUncategorized_classifierFallsBackWhenNoRuleMatches() = runTest {
        val unmatchedByRule = tx(1, "unknown")
        val txRepo = FakeTransactionRepository(uncategorized = listOf(unmatchedByRule))
        val engine = FakeCategoryRuleEngine(matches = emptyMap())
        val classifier = FakeTransactionClassifier(predictions = mapOf("unknown" to 42L))
        val useCase = DefaultCategorizeTransactionsUseCase(
            FakeNormalizer(), engine, FakeCategoryRuleRepository(rules = listOf(SOME_RULE)), txRepo, classifier,
        )

        val count = useCase.categorizeUncategorized(accountId = 1L)

        assertThat(count).isEqualTo(1)
        assertThat(txRepo.updates).containsExactly(Triple(1L, 42L, "UNKNOWN"))
    }

    @Test
    fun categorizeUncategorized_leavesUncategorizedWhenNeitherRuleNorClassifierMatch() = runTest {
        val unmatched = tx(1, "unknown")
        val txRepo = FakeTransactionRepository(uncategorized = listOf(unmatched))
        val useCase = DefaultCategorizeTransactionsUseCase(
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(rules = listOf(SOME_RULE)), txRepo,
            FakeTransactionClassifier(),
        )

        val count = useCase.categorizeUncategorized(accountId = 1L)

        assertThat(count).isEqualTo(0)
        assertThat(txRepo.updates).isEmpty()
    }

    @Test
    fun categorizeUncategorized_retrainsTheClassifierFromCurrentlyCategorizedTransactionsEveryCall() = runTest {
        val txRepo = FakeTransactionRepository(uncategorized = listOf(tx(1, "a")))
        val classifier = FakeTransactionClassifier()
        val useCase = DefaultCategorizeTransactionsUseCase(
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(rules = emptyList()), txRepo, classifier,
        )

        val firstBatch = listOf(tx(2, "first"))
        txRepo.categorized = firstBatch
        useCase.categorizeUncategorized(accountId = 1L)

        val secondBatch = listOf(tx(2, "first"), tx(3, "second"))
        txRepo.categorized = secondBatch
        useCase.categorizeUncategorized(accountId = 1L)

        assertThat(classifier.trainCalls).containsExactly(firstBatch, secondBatch).inOrder()
    }
}
