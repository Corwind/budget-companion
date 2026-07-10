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
                joinDescriptionAndMerchant(transaction.rawDescription, transaction.normalizedMerchant) to categoryId
            },
        )
    }

    override fun predict(description: String, merchant: String?): Long? =
        model.predict(joinDescriptionAndMerchant(description, merchant))
}
