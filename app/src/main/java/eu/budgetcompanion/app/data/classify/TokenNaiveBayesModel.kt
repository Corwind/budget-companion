package eu.budgetcompanion.app.data.classify

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToLong

private const val MIN_TRAINING_EXAMPLES = 5

/** Minimum log-likelihood margin the top label must have over the runner-up to be trusted. */
private const val MIN_CONFIDENCE_MARGIN = 1.0

/**
 * Splits on anything that is not a Unicode letter or digit. Using `\p{L}`/`\p{N}` (rather than the
 * ASCII-only `[a-z0-9]`) is essential for French bank text: accented letters (é, è, à, ç, ô, ï...)
 * are letters, not separators, so "épicerie" stays one token instead of fragmenting into "picerie"
 * or similar at the accent.
 */
private val TOKEN_SPLIT_REGEX = Regex("[^\\p{L}\\p{N}]+")

/**
 * Common French function words plus a few bank-statement boilerplate terms (card/transfer jargon
 * that appears on nearly every line, regardless of category, and would otherwise dilute the
 * merchant/category signal). Lowercase, matching the tokenizer's output.
 */
private val FRENCH_STOPWORDS = setOf(
    "le", "la", "les", "l", "de", "des", "du", "un", "une", "et", "ou", "pour", "avec", "chez",
    "vers", "par", "sur", "dans", "au", "aux", "ce", "cet", "cette", "ces", "mon", "ma", "mes",
    "ton", "ta", "tes", "son", "sa", "ses", "notre", "nos", "votre", "vos", "leur", "leurs",
    "carte", "paiement", "virement", "prelevement", "prélèvement", "vir", "cb", "sepa", "inst",
    "ref", "reference", "référence",
)

/**
 * Coarse amount signal so near-identical recurring transactions (same/similar amount, different
 * merchant text noise) reinforce each other during training and prediction. The absolute amount
 * (in whole euros) is rounded to the nearest 5€ bucket and emitted as a synthetic token, e.g. an
 * amount of -47.20€ or 52.00€ both become "amtband50" — sharing that token with any other
 * transaction in the same bucket regardless of description overlap.
 */
private const val AMOUNT_BUCKET_WIDTH_EUROS = 5L

internal fun amountBucketToken(amountCents: Long): String {
    val absEuros = abs(amountCents) / 100.0
    val bucket = (absEuros / AMOUNT_BUCKET_WIDTH_EUROS).roundToLong() * AMOUNT_BUCKET_WIDTH_EUROS
    return "amtband$bucket"
}

private val AMOUNT_BUCKET_TOKEN_REGEX = Regex("^amtband\\d+$")

private fun isAmountBucketToken(token: String): Boolean = AMOUNT_BUCKET_TOKEN_REGEX.matches(token)

/** A single training example: [text] tokenizes to features for [label], counted [weight] times. */
internal data class WeightedExample<L : Any>(val text: String, val label: L, val weight: Int = 1)

/**
 * A user's explicit, corrected label counts several times as much as one unreviewed automatic guess
 * towards that label's class prior (see [TokenNaiveBayesModel.train]) — chosen empirically as the
 * smallest weight that lets a handful of manual corrections outweigh a much larger pile of stale
 * automatic guesses for the same merchant (see the category-classifier learning end-to-end tests).
 */
internal const val MANUAL_LABEL_WEIGHT = 5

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

    /**
     * @param weight how many "votes" this example's label counts as towards that label's class prior
     *   (see [WeightedExample]). Deliberately affects only [docCountByLabel]/[totalDocs] (the class
     *   prior) — the per-token likelihood counts below always accumulate at their natural,
     *   un-weighted count. Weighting the likelihood counts too (i.e. literally duplicating the
     *   document [weight] times) was tried and rejected: it also inflates that label's
     *   totalTokensByLabel, which makes the Laplace-smoothed probability of any *unseen* token
     *   *harsher* for a heavily-weighted label — the opposite of what boosting a manually-corrected
     *   label is supposed to achieve. Shifting only the prior gives a manual correction real pull
     *   over a larger, unreviewed automatic majority without that side effect.
     */
    fun train(examples: List<WeightedExample<L>>) {
        tokenCountsByLabel.clear()
        totalTokensByLabel.clear()
        docCountByLabel.clear()
        vocabulary.clear()
        totalDocs = 0
        trained = examples.size >= MIN_TRAINING_EXAMPLES

        examples.forEach { (text, label, weight) ->
            val tokens = tokenize(text)
            val counts = tokenCountsByLabel.getOrPut(label) { mutableMapOf() }
            tokens.forEach { token ->
                counts[token] = (counts[token] ?: 0) + 1
                vocabulary.add(token)
            }
            totalTokensByLabel[label] = (totalTokensByLabel[label] ?: 0) + tokens.size
            docCountByLabel[label] = (docCountByLabel[label] ?: 0) + weight
            totalDocs += weight
        }
    }

    fun predict(text: String): L? {
        if (!trained || totalDocs == 0) return null
        val tokens = tokenize(text)
        if (tokens.isEmpty()) return null
        // With zero overlap with anything seen in training, smoothing alone can still make an
        // arbitrary label look "best" (especially with only one trained label) — refuse to guess.
        // The synthetic amount-bucket token (see [amountBucketToken]) is deliberately excluded from
        // this check: two transactions sharing only an amount bucket and nothing else meaningful
        // must not, by itself, count as "seen this before" — it is a reinforcing signal on top of
        // real text overlap, not a substitute for it.
        if (tokens.none { it in vocabulary && !isAmountBucketToken(it) }) return null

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

    private fun tokenize(text: String): List<String> = tokenizeText(text)
}

/**
 * Unicode-aware tokenizer shared by training and prediction (both must agree on tokens for a
 * token to ever match). Lowercases, splits on non-letter/non-digit runs, drops very short tokens
 * and French stopwords.
 */
internal fun tokenizeText(text: String): List<String> =
    text
        .lowercase()
        .split(TOKEN_SPLIT_REGEX)
        .filter { it.length >= 2 && it !in FRENCH_STOPWORDS }

/** Joins description and merchant into the single text blob the model tokenizes. */
internal fun joinDescriptionAndMerchant(description: String, merchant: String?): String =
    listOfNotNull(description, merchant).joinToString(" ")

/**
 * The full feature text the model trains/predicts on: description + merchant + a synthetic
 * amount-bucket token (see [amountBucketToken]) appended as an extra word so it tokenizes cleanly
 * alongside the text tokens.
 */
internal fun buildFeatureText(description: String, merchant: String?, amountCents: Long): String =
    "${joinDescriptionAndMerchant(description, merchant)} ${amountBucketToken(amountCents)}"
