package eu.budgetcompanion.app.domain.categorize

/**
 * Normalizes a raw statement description into a stable merchant string for matching — stripping
 * noise like dates, reference/card numbers and transaction-type prefixes, collapsing whitespace,
 * and upper-casing. Deterministic: the same input always yields the same output.
 */
interface MerchantNormalizer {
    fun normalize(rawDescription: String): String
}
