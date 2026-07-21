package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.model.Transaction

/**
 * Normalized Levenshtein similarity between [a] and [b]: 1.0 for identical strings, 0.0 for
 * maximally different strings of the compared lengths. Two empty strings are considered identical.
 */
fun stringSimilarity(a: String, b: String): Double {
    val lowerA = a.lowercase()
    val lowerB = b.lowercase()
    val maxLength = maxOf(lowerA.length, lowerB.length, 1)
    return 1.0 - levenshteinDistance(lowerA, lowerB).toDouble() / maxLength
}

private fun levenshteinDistance(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length

    var previousRow = IntArray(b.length + 1) { it }
    var currentRow = IntArray(b.length + 1)

    for (i in 1..a.length) {
        currentRow[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            currentRow[j] = minOf(
                previousRow[j] + 1,
                currentRow[j - 1] + 1,
                previousRow[j - 1] + cost,
            )
        }
        val tmp = previousRow
        previousRow = currentRow
        currentRow = tmp
    }
    return previousRow[b.length]
}

private fun Transaction.matchKey(): String = normalizedMerchant ?: rawDescription

/**
 * Finds all transactions in [all] that are "similar" to any of the transactions identified by
 * [referenceIds]: same amount, and either an exact (case-insensitive) match of merchant/description,
 * or a merchant/description similarity ratio greater than 0.9.
 */
fun computeSimilarTransactionIds(all: List<Transaction>, referenceIds: List<Long>): List<Long> {
    if (referenceIds.isEmpty()) return emptyList()
    val referenceIdSet = referenceIds.toSet()
    val refs = all.filter { it.id in referenceIdSet }
    if (refs.isEmpty()) return emptyList()

    return all
        .filter { tx ->
            refs.any { ref -> isSimilar(tx, ref) }
        }
        .map { it.id }
}

private fun isSimilar(tx: Transaction, ref: Transaction): Boolean {
    if (tx.id == ref.id) return false
    if (tx.amountCents != ref.amountCents) return false

    val txKey = tx.matchKey()
    val refKey = ref.matchKey()
    return txKey.equals(refKey, ignoreCase = true) || stringSimilarity(txKey, refKey) > 0.9
}
