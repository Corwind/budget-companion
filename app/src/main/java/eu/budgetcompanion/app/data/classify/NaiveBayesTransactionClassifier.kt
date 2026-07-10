package eu.budgetcompanion.app.data.classify

import eu.budgetcompanion.app.domain.classify.TransactionClassifier
import eu.budgetcompanion.app.domain.model.Transaction

/**
 * Predicts a categoryId via [TokenNaiveBayesModel] trained on already-categorized transactions.
 */
class NaiveBayesTransactionClassifier : TransactionClassifier {

    private val model = TokenNaiveBayesModel<Long>()

    override suspend fun train(labeled: List<Transaction>) {
        model.train(
            labeled.mapNotNull { transaction ->
                val categoryId = transaction.categoryId ?: return@mapNotNull null
                buildFeatureText(transaction.rawDescription, transaction.normalizedMerchant, transaction.amountCents) to categoryId
            },
        )
    }

    override fun predict(description: String, merchant: String?, amountCents: Long): Long? =
        model.predict(buildFeatureText(description, merchant, amountCents))
}
