package eu.budgetcompanion.app.data.classify

import eu.budgetcompanion.app.domain.classify.NeedsWantsClassifier
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction

/**
 * Predicts a [NeedsWants] tag via [TokenNaiveBayesModel] trained on transactions the user has
 * already manually tagged. There is no rule-engine equivalent for needs/wants, so this classifier
 * is the sole automatic source of a guess — its cold-start/no-overlap/confidence guards (inherited
 * from [TokenNaiveBayesModel]) are what keep it from ever forcing a low-confidence guess.
 */
class NaiveBayesNeedsWantsClassifier : NeedsWantsClassifier {

    private val model = TokenNaiveBayesModel<NeedsWants>()

    override suspend fun train(labeled: List<Transaction>) {
        model.train(
            labeled.mapNotNull { transaction ->
                val tag = transaction.needsWantsTag ?: return@mapNotNull null
                WeightedExample(
                    text = buildFeatureText(transaction.rawDescription, transaction.normalizedMerchant, transaction.amountCents),
                    label = tag,
                    weight = if (transaction.needsWantsManuallySet) MANUAL_LABEL_WEIGHT else 1,
                )
            },
        )
    }

    override fun predict(description: String, merchant: String?, amountCents: Long): NeedsWants? =
        model.predict(buildFeatureText(description, merchant, amountCents))
}
