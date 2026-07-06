package eu.budgetcompanion.app.data.categorize

import eu.budgetcompanion.app.domain.categorize.CategoryRuleEngine
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.MatcherType

class DefaultCategoryRuleEngine : CategoryRuleEngine {

    override fun categorize(
        normalizedMerchant: String,
        rawDescription: String,
        rules: List<CategoryRule>,
    ): Long? {
        val orderedRules = rules.sortedWith(
            compareByDescending<CategoryRule> { it.priority }.thenBy { it.id },
        )
        for (rule in orderedRules) {
            if (!rule.enabled) continue
            if (matches(rule, normalizedMerchant, rawDescription)) {
                return rule.categoryId
            }
        }
        return null
    }

    private fun matches(rule: CategoryRule, normalizedMerchant: String, rawDescription: String): Boolean {
        // A blank pattern would otherwise match every transaction (empty substring / empty regex);
        // treat it as a no-op rule rather than a catch-all.
        if (rule.pattern.isBlank()) return false
        return when (rule.matcherType) {
            MatcherType.KEYWORD ->
                normalizedMerchant.contains(rule.pattern, ignoreCase = true)
            MatcherType.MERCHANT ->
                normalizedMerchant.trim().equals(rule.pattern.trim(), ignoreCase = true)
            MatcherType.REGEX ->
                try {
                    Regex(rule.pattern, RegexOption.IGNORE_CASE).containsMatchIn(rawDescription)
                } catch (e: Exception) {
                    false
                }
        }
    }
}
