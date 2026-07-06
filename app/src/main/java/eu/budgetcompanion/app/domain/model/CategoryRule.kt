package eu.budgetcompanion.app.domain.model

/**
 * An auto-categorization rule: when [pattern] matches a transaction (per [matcherType]), the
 * transaction is assigned [categoryId]. Rules are evaluated highest-[priority] first; the first
 * match wins. User-created rules (e.g. from a manual correction) get a high priority so they beat
 * seeded rules.
 */
data class CategoryRule(
    val id: Long = 0,
    val matcherType: MatcherType,
    val pattern: String,
    val categoryId: Long,
    val priority: Int,
    val enabled: Boolean = true,
)

enum class MatcherType {
    /** Case-insensitive substring match against the normalized merchant. */
    KEYWORD,

    /** Exact (case-insensitive) match against the normalized merchant. */
    MERCHANT,

    /** Regex match against the raw description. Invalid patterns never match (never throw). */
    REGEX,
}
