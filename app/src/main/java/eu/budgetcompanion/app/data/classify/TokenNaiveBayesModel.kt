package eu.budgetcompanion.app.data.classify

import kotlin.math.ln

private const val MIN_TRAINING_EXAMPLES = 5

/** Minimum log-likelihood margin the top label must have over the runner-up to be trusted. */
private const val MIN_CONFIDENCE_MARGIN = 1.0

private val TOKEN_SPLIT_REGEX = Regex("[^a-z0-9]+")

/**
 * Label-agnostic multinomial Naive Bayes over tokenized merchant+description text, with Laplace
 * smoothing. Shared machinery behind both category ([NaiveBayesTransactionClassifier]) and
 * needs/wants ([NaiveBayesNeedsWantsClassifier]) predictions — only the label type [L] and the
 * training-example extraction differ. Pure in-memory model: [train] is called fresh before each
 * [predict] run, so there is never a stale-model class of bug.
 */
internal class TokenNaiveBayesModel<L : Any> {

    private var trained = false
    private val tokenCountsByLabel = mutableMapOf<L, MutableMap<String, Int>>()
    private val totalTokensByLabel = mutableMapOf<L, Int>()
    private val docCountByLabel = mutableMapOf<L, Int>()
    private var totalDocs = 0
    private val vocabulary = mutableSetOf<String>()

    fun train(examples: List<Pair<String, L>>) {
        tokenCountsByLabel.clear()
        totalTokensByLabel.clear()
        docCountByLabel.clear()
        vocabulary.clear()
        totalDocs = 0
        trained = examples.size >= MIN_TRAINING_EXAMPLES

        examples.forEach { (text, label) ->
            val tokens = tokenize(text)
            val counts = tokenCountsByLabel.getOrPut(label) { mutableMapOf() }
            tokens.forEach { token ->
                counts[token] = (counts[token] ?: 0) + 1
                vocabulary.add(token)
            }
            totalTokensByLabel[label] = (totalTokensByLabel[label] ?: 0) + tokens.size
            docCountByLabel[label] = (docCountByLabel[label] ?: 0) + 1
            totalDocs++
        }
    }

    fun predict(text: String): L? {
        if (!trained || totalDocs == 0) return null
        val tokens = tokenize(text)
        if (tokens.isEmpty()) return null
        // With zero overlap with anything seen in training, smoothing alone can still make an
        // arbitrary label look "best" (especially with only one trained label) — refuse to guess.
        if (tokens.none { it in vocabulary }) return null

        val vocabSize = vocabulary.size
        val scores = docCountByLabel.keys.associateWith { label ->
            val prior = ln(docCountByLabel.getValue(label).toDouble() / totalDocs)
            val totalTokens = totalTokensByLabel[label] ?: 0
            val counts = tokenCountsByLabel[label] ?: emptyMap()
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

    private fun tokenize(text: String): List<String> =
        text
            .lowercase()
            .split(TOKEN_SPLIT_REGEX)
            .filter { it.length >= 2 }
}

/** Joins description and merchant into the single text blob the model tokenizes. */
internal fun joinDescriptionAndMerchant(description: String, merchant: String?): String =
    listOfNotNull(description, merchant).joinToString(" ")
