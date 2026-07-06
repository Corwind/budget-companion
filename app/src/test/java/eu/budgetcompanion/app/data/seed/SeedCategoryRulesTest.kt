package eu.budgetcompanion.app.data.seed

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.MatcherType
import org.junit.Test

class SeedCategoryRulesTest {

    @Test
    fun rules_referenceOnlyKnownCategoryNames() {
        val categoryNames = SeedCategories.categories.map { it.name }.toSet()

        assertThat(SeedCategoryRules.rules).isNotEmpty()
        SeedCategoryRules.rules.forEach {
            assertThat(categoryNames).contains(it.categoryName)
        }
    }

    @Test
    fun rules_areKeywordMatchersWithLowPriority() {
        SeedCategoryRules.rules.forEach {
            assertThat(it.matcherType).isEqualTo(MatcherType.KEYWORD)
            assertThat(it.priority).isEqualTo(100)
            assertThat(it.pattern).isNotEmpty()
        }
    }

    @Test
    fun rules_havePatternsUniquePerRule() {
        assertThat(SeedCategoryRules.rules.map { it.pattern }).containsNoDuplicates()
    }
}
