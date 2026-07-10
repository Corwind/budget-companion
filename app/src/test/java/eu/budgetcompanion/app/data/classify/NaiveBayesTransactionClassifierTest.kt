package eu.budgetcompanion.app.data.classify

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Test

private const val GROCERIES = 1L
private const val TRANSPORT = 2L

private fun tx(description: String, categoryId: Long?) = Transaction(
    accountId = 1L,
    date = LocalDate.of(2026, 1, 1),
    amountCents = -100,
    rawDescription = description,
    categoryId = categoryId,
    dedupKey = description,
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

        assertThat(classifier.predict("CARREFOUR PARIS 99", null)).isEqualTo(GROCERIES)
        assertThat(classifier.predict("UBER TRIP 999", null)).isEqualTo(TRANSPORT)
    }

    @Test
    fun `returns null for wildly unrelated unseen text`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples + transportExamples)

        assertThat(classifier.predict("ZZZQQQXXX NONSENSE TOKEN", null)).isNull()
    }

    @Test
    fun `returns null below the minimum training example count`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples.take(2))

        assertThat(classifier.predict("CARREFOUR PARIS 99", null)).isNull()
    }

    @Test
    fun `returns null when never trained`() {
        val classifier = NaiveBayesTransactionClassifier()

        assertThat(classifier.predict("CARREFOUR PARIS 99", null)).isNull()
    }

    @Test
    fun `is deterministic given the same input`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples + transportExamples)

        val first = classifier.predict("CARREFOUR PARIS 99", null)
        val second = classifier.predict("CARREFOUR PARIS 99", null)

        assertThat(first).isEqualTo(second)
    }

    @Test
    fun `tokenization is case and punctuation insensitive`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples + transportExamples)

        assertThat(classifier.predict("uber*trip999", null)).isEqualTo(TRANSPORT)
    }

    @Test
    fun `handles blank description gracefully`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples + transportExamples)

        assertThat(classifier.predict("", null)).isNull()
        assertThat(classifier.predict("   ", null)).isNull()
    }

    @Test
    fun `retraining picks up newly categorized transactions with no caching of the old model`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples)
        assertThat(classifier.predict("UBER TRIP 999", null)).isNull()

        classifier.train(groceriesExamples + transportExamples)

        assertThat(classifier.predict("UBER TRIP 999", null)).isEqualTo(TRANSPORT)
    }

    @Test
    fun `merchant text also contributes to classification`() = runTest {
        val classifier = NaiveBayesTransactionClassifier()
        classifier.train(groceriesExamples + transportExamples)

        assertThat(classifier.predict("payment 12345", "CARREFOUR")).isEqualTo(GROCERIES)
    }
}
