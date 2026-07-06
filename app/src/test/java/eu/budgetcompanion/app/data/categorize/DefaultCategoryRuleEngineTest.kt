package eu.budgetcompanion.app.data.categorize

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.MatcherType
import org.junit.Test

class DefaultCategoryRuleEngineTest {

    private val engine = DefaultCategoryRuleEngine()

    @Test
    fun `returns null when no rules provided`() {
        val result = engine.categorize("CARREFOUR", "CB CARREFOUR", emptyList())
        assertThat(result).isNull()
    }

    @Test
    fun `returns null when no rule matches`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.KEYWORD, pattern = "FNAC", categoryId = 10, priority = 1),
        )
        val result = engine.categorize("CARREFOUR", "CB CARREFOUR", rules)
        assertThat(result).isNull()
    }

    @Test
    fun `keyword matcher matches case insensitive substring`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.KEYWORD, pattern = "carre", categoryId = 10, priority = 1),
        )
        val result = engine.categorize("CARREFOUR MARKET", "CB CARREFOUR MARKET", rules)
        assertThat(result).isEqualTo(10)
    }

    @Test
    fun `keyword matcher does not match when substring absent`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.KEYWORD, pattern = "FNAC", categoryId = 10, priority = 1),
        )
        val result = engine.categorize("CARREFOUR MARKET", "CB CARREFOUR MARKET", rules)
        assertThat(result).isNull()
    }

    @Test
    fun `merchant matcher matches exact case insensitive trimmed value`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.MERCHANT, pattern = " carrefour market ", categoryId = 10, priority = 1),
        )
        val result = engine.categorize("CARREFOUR MARKET", "CB CARREFOUR MARKET", rules)
        assertThat(result).isEqualTo(10)
    }

    @Test
    fun `merchant matcher does not match partial value`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.MERCHANT, pattern = "CARREFOUR", categoryId = 10, priority = 1),
        )
        val result = engine.categorize("CARREFOUR MARKET", "CB CARREFOUR MARKET", rules)
        assertThat(result).isNull()
    }

    @Test
    fun `regex matcher matches against raw description`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.REGEX, pattern = "CARR\\w+", categoryId = 10, priority = 1),
        )
        val result = engine.categorize("CARREFOUR", "CB CARREFOUR MARKET", rules)
        assertThat(result).isEqualTo(10)
    }

    @Test
    fun `regex matcher is case insensitive`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.REGEX, pattern = "carrefour", categoryId = 10, priority = 1),
        )
        val result = engine.categorize("CARREFOUR", "CB CARREFOUR MARKET", rules)
        assertThat(result).isEqualTo(10)
    }

    @Test
    fun `regex matcher does not match unrelated raw description`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.REGEX, pattern = "FNAC", categoryId = 10, priority = 1),
        )
        val result = engine.categorize("CARREFOUR", "CB CARREFOUR MARKET", rules)
        assertThat(result).isNull()
    }

    @Test
    fun `invalid regex never throws and never matches`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.REGEX, pattern = "[invalid(", categoryId = 10, priority = 1),
        )
        val result = engine.categorize("CARREFOUR", "CB CARREFOUR MARKET", rules)
        assertThat(result).isNull()
    }

    @Test
    fun `higher priority rule wins over lower priority match`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.KEYWORD, pattern = "CARREFOUR", categoryId = 10, priority = 1),
            CategoryRule(id = 2, matcherType = MatcherType.KEYWORD, pattern = "CARREFOUR", categoryId = 20, priority = 5),
        )
        val result = engine.categorize("CARREFOUR MARKET", "CB CARREFOUR MARKET", rules)
        assertThat(result).isEqualTo(20)
    }

    @Test
    fun `evaluates rules regardless of input list order`() {
        val rules = listOf(
            CategoryRule(id = 2, matcherType = MatcherType.KEYWORD, pattern = "CARREFOUR", categoryId = 20, priority = 5),
            CategoryRule(id = 1, matcherType = MatcherType.KEYWORD, pattern = "CARREFOUR", categoryId = 10, priority = 1),
        )
        val result = engine.categorize("CARREFOUR MARKET", "CB CARREFOUR MARKET", rules)
        assertThat(result).isEqualTo(20)
    }

    @Test
    fun `disabled rule is skipped even with highest priority`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.KEYWORD, pattern = "CARREFOUR", categoryId = 10, priority = 10, enabled = false),
            CategoryRule(id = 2, matcherType = MatcherType.KEYWORD, pattern = "CARREFOUR", categoryId = 20, priority = 1),
        )
        val result = engine.categorize("CARREFOUR MARKET", "CB CARREFOUR MARKET", rules)
        assertThat(result).isEqualTo(20)
    }

    @Test
    fun `all rules disabled returns null`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.KEYWORD, pattern = "CARREFOUR", categoryId = 10, priority = 1, enabled = false),
        )
        val result = engine.categorize("CARREFOUR MARKET", "CB CARREFOUR MARKET", rules)
        assertThat(result).isNull()
    }

    @Test
    fun `same priority ties broken by lower id first`() {
        val rules = listOf(
            CategoryRule(id = 5, matcherType = MatcherType.KEYWORD, pattern = "CARREFOUR", categoryId = 50, priority = 1),
            CategoryRule(id = 2, matcherType = MatcherType.KEYWORD, pattern = "CARREFOUR", categoryId = 20, priority = 1),
        )
        val result = engine.categorize("CARREFOUR MARKET", "CB CARREFOUR MARKET", rules)
        assertThat(result).isEqualTo(20)
    }

    @Test
    fun `first matching rule wins when multiple rules match at same priority tier ordering`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.KEYWORD, pattern = "MARKET", categoryId = 10, priority = 3),
            CategoryRule(id = 2, matcherType = MatcherType.KEYWORD, pattern = "CARREFOUR", categoryId = 20, priority = 3),
        )
        val result = engine.categorize("CARREFOUR MARKET", "CB CARREFOUR MARKET", rules)
        assertThat(result).isEqualTo(10)
    }

    @Test
    fun `keyword matches the normalized merchant not the raw description`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.KEYWORD, pattern = "CB", categoryId = 10, priority = 1),
        )
        // "CB" is present only in the raw description, not the normalized merchant.
        val result = engine.categorize("CARREFOUR", "CB CARREFOUR", rules)
        assertThat(result).isNull()
    }

    @Test
    fun `blank pattern rule never matches instead of matching everything`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.KEYWORD, pattern = "", categoryId = 10, priority = 5),
            CategoryRule(id = 2, matcherType = MatcherType.MERCHANT, pattern = "   ", categoryId = 20, priority = 4),
        )
        val result = engine.categorize("CARREFOUR", "CB CARREFOUR", rules)
        assertThat(result).isNull()
    }

    @Test
    fun `regex matches the raw description not the normalized merchant`() {
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.REGEX, pattern = "^CB", categoryId = 10, priority = 1),
        )
        // "^CB" only matches the raw description; the normalized merchant starts with CARREFOUR.
        val result = engine.categorize("CARREFOUR", "CB CARREFOUR", rules)
        assertThat(result).isEqualTo(10)
    }
}
