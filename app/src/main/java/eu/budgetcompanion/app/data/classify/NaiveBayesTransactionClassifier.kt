package eu.budgetcompanion.app.data.classify

import eu.budgetcompanion.app.domain.classify.TransactionClassifier
import eu.budgetcompanion.app.domain.model.Transaction
import kotlin.math.ln

private const val MIN_TRAINING_EXAMPLES = 5

/** Minimum log-likelihood margin the top category must have over the runner-up to be trusted. */
private const val MIN_CONFIDENCE_MARGIN = 1.0

private val TOKEN_SPLIT_REGEX = Regex("[^a-z0-9]+")

/**
 * Multinomial Naive Bayes over tokenized merchant+description text, with Laplace smoothing.
 * Pure in-memory model — [train] is called fresh before each [predict] run by the categorization
 * use case, so there is never a stale-model class of bug.
 */
class NaiveBayesTransactionClassifier : TransactionClassifier {

    private var trained = false
    private val tokenCountsByCategory = mutableMapOf<Long, MutableMap<String, Int>>()
    private val totalTokensByCategory = mutableMapOf<Long, Int>()
    private val docCountByCategory = mutableMapOf<Long, Int>()
    private var totalDocs = 0
    private val vocabulary = mutableSetOf<String>()

    override suspend fun train(labeled: List<Transaction>) {
        tokenCountsByCategory.clear()
        totalTokensByCategory.clear()
        docCountByCategory.clear()
        vocabulary.clear()
        totalDocs = 0
        trained = labeled.size >= MIN_TRAINING_EXAMPLES

        labeled.forEach { transaction ->
            val categoryId = transaction.categoryId ?: return@forEach
            val tokens = tokenize(transaction.rawDescription, transaction.normalizedMerchant)
            val counts = tokenCountsByCategory.getOrPut(categoryId) { mutableMapOf() }
            tokens.forEach { token ->
                counts[token] = (counts[token] ?: 0) + 1
                vocabulary.add(token)
            }
            totalTokensByCategory[categoryId] = (totalTokensByCategory[categoryId] ?: 0) + tokens.size
            docCountByCategory[categoryId] = (docCountByCategory[categoryId] ?: 0) + 1
            totalDocs++
        }
    }

    override fun predict(description: String, merchant: String?): Long? {
        if (!trained || totalDocs == 0) return null
        val tokens = tokenize(description, merchant)
        if (tokens.isEmpty()) return null
        // With zero overlap with anything seen in training, smoothing alone can still make an
        // arbitrary category look "best" (especially with only one trained category) — refuse to guess.
        if (tokens.none { it in vocabulary }) return null

        val vocabSize = vocabulary.size
        val scores = docCountByCategory.keys.associateWith { categoryId ->
            val prior = ln(docCountByCategory.getValue(categoryId).toDouble() / totalDocs)
            val totalTokens = totalTokensByCategory[categoryId] ?: 0
            val counts = tokenCountsByCategory[categoryId] ?: emptyMap()
            val likelihood = tokens.sumOf { token ->
                val count = counts[token] ?: 0
                ln((count + 1).toDouble() / (totalTokens + vocabSize))
            }
            prior + likelihood
        }
        if (scores.isEmpty()) return null

        val ranked = scores.entries.sortedByDescending { it.value }
        val best = ranked[0]
        val runnerUp = ranked.getOrNull(1)
        if (runnerUp != null && best.value - runnerUp.value < MIN_CONFIDENCE_MARGIN) return null
        return best.key
    }

    private fun tokenize(description: String, merchant: String?): List<String> =
        listOfNotNull(description, merchant)
            .joinToString(" ")
            .lowercase()
            .split(TOKEN_SPLIT_REGEX)
            .filter { it.length >= 2 }
}
