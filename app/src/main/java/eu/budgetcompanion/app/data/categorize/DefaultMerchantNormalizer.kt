package eu.budgetcompanion.app.data.categorize

import eu.budgetcompanion.app.domain.categorize.MerchantNormalizer

class DefaultMerchantNormalizer : MerchantNormalizer {

    override fun normalize(rawDescription: String): String {
        var result = rawDescription.uppercase()
        result = DATE_REGEX.replace(result, " ")
        result = PUNCTUATION_REGEX.replace(result, " ")
        result = STANDALONE_DIGITS_REGEX.replace(result, " ")
        result = WHITESPACE_REGEX.replace(result, " ").trim()
        // Strip prefixes last: a prefix can be exposed only after dates/digits between it and the
        // merchant are removed (e.g. "ACHAT 15/03 CB CARREFOUR" -> "ACHAT CB CARREFOUR" -> "CARREFOUR").
        result = stripLeadingPrefixes(result)
        return WHITESPACE_REGEX.replace(result, " ").trim()
    }

    private fun stripLeadingPrefixes(input: String): String {
        var result = input.trim()
        var changed = true
        while (changed) {
            changed = false
            for (prefix in PREFIXES) {
                val regex = Regex("^${Regex.escape(prefix)}\\b\\s*")
                if (regex.containsMatchIn(result)) {
                    result = regex.replaceFirst(result, "").trim()
                    changed = true
                    break
                }
            }
        }
        return result
    }

    private companion object {
        // Longest first so multi-word prefixes take precedence over shorter overlapping ones.
        val PREFIXES = listOf(
            "PAIEMENT PAR CARTE",
            "PAIEMENT CB",
            "PRELEVEMENT",
            "VIREMENT",
            "ACHAT",
            "PRLV",
            "VIR",
            "CB",
        )
        val DATE_REGEX = Regex("\\b\\d{4}-\\d{2}-\\d{2}\\b|\\b\\d{1,2}[./]\\d{1,2}(?:[./]\\d{2,4})?\\b")
        val PUNCTUATION_REGEX = Regex("[^\\p{L}\\p{N} ]")
        val STANDALONE_DIGITS_REGEX = Regex("\\b\\d+\\b")
        val WHITESPACE_REGEX = Regex("\\s+")
    }
}
