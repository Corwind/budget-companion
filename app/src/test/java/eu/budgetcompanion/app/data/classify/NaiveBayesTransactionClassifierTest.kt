package eu.budgetcompanion.app.data.classify

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Test

private const val GROCERIES = 1L
private const val TRANSPORT = 2L

private var nextDedupKey = 0

private fun tx(description: String, categoryId: Long?, amountCents: Long = -100L) = Transaction(
    accountId = 1L,
    date = LocalDate.of(2026, 1, 1),
    amountCents = amountCents,
    rawDescription = description,
    categoryId = categoryId,
    dedupKey = "$description-${nextDedupKey++}",
)

class NaiveBayesTransactionClassifierTest {

    private val groceriesExamples = listOf(
        tx("CARREFOUR PARIS 12", GROCERIES),
        tx("CARREFOUR MARKET LYON", GROCERIES),
        tx("CARREFOUR CITY", GROCERIES),
        tx("MONOPRIX GROCERIES", GROCERIES),
        tx("CARREFOUR EXPRESS", GROCERIES),
    )
    private val transportExamples = listOf(
        tx("UBER TRIP 123", TRANSPORT),
        tx("UBER *TRIP 456", TRANSPORT),
        tx("UBER RIDE PARIS", TRANSPORT),
        tx("SNCF TRAIN TICKET", TRANSPORT),
        tx("UBER TRIP 789", TRANSPORT),
    )

    @Test
    fun `predicts the correct category for a near-identical unseen description`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples + transportExamples)

        assertThat(classifier.predict("CARREFOUR PARIS 99", null, -100L)).isEqualTo(GROCERIES)
        assertThat(classifier.predict("UBER TRIP 999", null, -100L)).isEqualTo(TRANSPORT)
    }

    @Test
    fun `returns null for wildly unrelated unseen text`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples + transportExamples)

        assertThat(classifier.predict("ZZZQQQXXX NONSENSE TOKEN", null, -100L)).isNull()
    }

    @Test
    fun `returns null below the minimum training example count`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples.take(2))

        assertThat(classifier.predict("CARREFOUR PARIS 99", null, -100L)).isNull()
    }

    @Test
    fun `returns null when never trained`() {
        val classifier = NaiveBayesTransactionClassifier()

        assertThat(classifier.predict("CARREFOUR PARIS 99", null, -100L)).isNull()
    }

    @Test
    fun `is deterministic given the same input`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples + transportExamples)

        val first = classifier.predict("CARREFOUR PARIS 99", null, -100L)
        val second = classifier.predict("CARREFOUR PARIS 99", null, -100L)

        assertThat(first).isEqualTo(second)
    }

    @Test
    fun `tokenization is case and punctuation insensitive`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples + transportExamples)

        assertThat(classifier.predict("uber*trip999", null, -100L)).isEqualTo(TRANSPORT)
    }

    @Test
    fun `handles blank description gracefully`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples + transportExamples)

        assertThat(classifier.predict("", null, -100L)).isNull()
        assertThat(classifier.predict("   ", null, -100L)).isNull()
    }

    @Test
    fun `retraining picks up newly categorized transactions with no caching of the old model`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples)
        assertThat(classifier.predict("UBER TRIP 999", null, -100L)).isNull()

        classifier.train(groceriesExamples + transportExamples)

        assertThat(classifier.predict("UBER TRIP 999", null, -100L)).isEqualTo(TRANSPORT)
    }

    @Test
    fun `merchant text also contributes to classification`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples + transportExamples)

        assertThat(classifier.predict("payment 12345", "CARREFOUR", -100L)).isEqualTo(GROCERIES)
    }

    @Test
    fun `recognizes accented French words as coherent single tokens, not fragmented at the accent`() = runTest {
        val energy = 3L
        val groceries = listOf(
            tx("PAIEMENT CB BOULANGERIE ÉPI D'OR", GROCERIES),
            tx("CB CARREFOUR MARKET PARIS 14/03", GROCERIES),
            tx("PAIEMENT CB ÉPICERIE DU COIN", GROCERIES),
            tx("CB MONOPRIX ÉPICERIE FINE", GROCERIES),
            tx("PAIEMENT CB BOULANGERIE PATISSERIE", GROCERIES),
        )
        val energyExamples = listOf(
            tx("PRLV SEPA EDF ELECTRICITE", energy),
            tx("PRELEVEMENT EDF ELECTRICITE FACTURE", energy),
            tx("PRLV SEPA ENGIE ELECTRICITE GAZ", energy),
            tx("PRELEVEMENT EDF FACTURE ELECTRICITE", energy),
            tx("PRLV SEPA ENGIE GAZ FACTURE", energy),
        )
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceries + energyExamples)

        // "épicerie" must survive as one word to match training data seen under "ÉPICERIE" — a
        // naive ASCII-only split would fragment it at the "é" and lose the signal entirely.
        assertThat(classifier.predict("PAIEMENT CB ÉPICERIE PARIS", null, -100L)).isEqualTo(GROCERIES)
    }

    @Test
    fun `filters French stopwords without losing the merchant signal`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples + transportExamples)

        // "virement" and "carte" are common banking stopwords that appear regardless of category;
        // "CARREFOUR" is the only category-discriminating token in this description.
        assertThat(classifier.predict("VIREMENT CARTE CARREFOUR PARIS", null, -100L)).isEqualTo(GROCERIES)
    }

    @Test
    fun `tokenization is consistent between training-time and prediction-time text for accented input`() = runTest {
        val energy = 3L
        val examples = listOf(
            tx("PRELEVEMENT EDF ÉLECTRICITÉ", energy),
            tx("PRELEVEMENT EDF ÉLECTRICITÉ FACTURE", energy),
            tx("PRELEVEMENT ENGIE ÉLECTRICITÉ", energy),
            tx("PRELEVEMENT EDF ÉLECTRICITÉ MENSUEL", energy),
            tx("PRELEVEMENT ENGIE ÉLECTRICITÉ GAZ", energy),
        )
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(examples + transportExamples)

        // Same word, different case — must tokenize identically at train time and predict time.
        assertThat(classifier.predict("prelevement edf électricité", null, -100L)).isEqualTo(energy)
    }

    @Test
    fun `amount bucket lets identical-amount transactions be classified when text alone is ambiguous`() = runTest {
        val subscriptionA = 10L
        val subscriptionB = 11L
        val examplesA = List(5) { tx("ONLINE SERVICE PAYMENT", subscriptionA, amountCents = -999L) }
        val examplesB = List(5) { tx("ONLINE SERVICE PAYMENT", subscriptionB, amountCents = -2499L) }
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(examplesA + examplesB)

        assertThat(classifier.predict("ONLINE SERVICE PAYMENT", null, -999L)).isEqualTo(subscriptionA)
        assertThat(classifier.predict("ONLINE SERVICE PAYMENT", null, -2499L)).isEqualTo(subscriptionB)
    }
}
