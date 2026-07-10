package eu.budgetcompanion.app.domain.classify

import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction

/**
 * A statistical fallback for the independent needs/wants tag, trained from the user's own already
 * manually-tagged transactions. There is no rule engine for needs/wants (it is manual-only), so this
 * classifier is the sole source of an automatic guess. Retrained fresh on every use, mirroring
 * [TransactionClassifier].
 */
interface NeedsWantsClassifier {
    suspend fun train(labeled: List<Transaction>)

    /**
     * @param amountCents the transaction's signed amount, used as a coarse recurrence signal
     *   (same/similar amount reinforces similar past transactions) alongside the text.
     * @return a predicted [NeedsWants] tag, or null when untrained or not confident enough to guess.
     */
    fun predict(description: String, merchant: String?, amountCents: Long): NeedsWants?
}
