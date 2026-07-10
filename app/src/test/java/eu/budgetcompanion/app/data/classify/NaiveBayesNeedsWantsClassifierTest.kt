package eu.budgetcompanion.app.data.classify

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Test

private fun tx(description: String, tag: NeedsWants?) = Transaction(
    accountId = 1L,
    date = LocalDate.of(2026, 1, 1),
    amountCents = -100,
    rawDescription = description,
    needsWantsTag = tag,
    dedupKey = description,
)

class NaiveBayesNeedsWantsClassifierTest {

    private val needsExamples = listOf(
        tx("SNCF TRAIN TICKET", NeedsWants.NEEDS),
        tx("EDF ELECTRICITY BILL", NeedsWants.NEEDS),
        tx("RENT DUE MONTHLY", NeedsWants.NEEDS),
        tx("PHARMACY MEDICINE", NeedsWants.NEEDS),
        tx("SNCF SEASON PASS", NeedsWants.NEEDS),
    )
    private val wantsExamples = listOf(
        tx("UBER TRIP 123", NeedsWants.WANTS),
        tx("NETFLIX SUBSCRIPTION", NeedsWants.WANTS),
        tx("RESTAURANT DINNER", NeedsWants.WANTS),
        tx("UBER RIDE PARIS", NeedsWants.WANTS),
        tx("UBER TRIP 789", NeedsWants.WANTS),
    )

    @Test
    fun `predicts the correct tag for a near-identical unseen description`() = runTest {
        val classifier = NaiveBayesNeedsWantsClassifier()
        classifier.train(needsExamples + wantsExamples)

        assertThat(classifier.predict("SNCF TRAIN TICKET 99", null)).isEqualTo(NeedsWants.NEEDS)
        assertThat(classifier.predict("UBER TRIP 999", null)).isEqualTo(NeedsWants.WANTS)
    }

    @Test
    fun `returns null for wildly unrelated unseen text`() = runTest {
        val classifier = NaiveBayesNeedsWantsClassifier()
        classifier.train(needsExamples + wantsExamples)

        assertThat(classifier.predict("ZZZQQQXXX NONSENSE TOKEN", null)).isNull()
    }

    @Test
    fun `returns null below the minimum training example count`() = runTest {
        val classifier = NaiveBayesNeedsWantsClassifier()
        classifier.train(needsExamples.take(2))

        assertThat(classifier.predict("SNCF TRAIN TICKET 99", null)).isNull()
    }

    @Test
    fun `returns null when never trained`() {
        val classifier = NaiveBayesNeedsWantsClassifier()

        assertThat(classifier.predict("SNCF TRAIN TICKET 99", null)).isNull()
    }

    @Test
    fun `ignores transactions without a manual needs-wants tag when training`() = runTest {
        val classifier = NaiveBayesNeedsWantsClassifier()
        val untagged = listOf(
            tx("A", null), tx("B", null), tx("C", null), tx("D", null), tx("E", null),
        )
        classifier.train(untagged)

        assertThat(classifier.predict("A", null)).isNull()
    }

    @Test
    fun `retraining picks up newly tagged transactions with no caching of the old model`() = runTest {
        val classifier = NaiveBayesNeedsWantsClassifier()
        classifier.train(needsExamples)
        assertThat(classifier.predict("UBER TRIP 999", null)).isNull()

        classifier.train(needsExamples + wantsExamples)

        assertThat(classifier.predict("UBER TRIP 999", null)).isEqualTo(NeedsWants.WANTS)
    }

    @Test
    fun `merchant text also contributes to classification`() = runTest {
        val classifier = NaiveBayesNeedsWantsClassifier()
        classifier.train(needsExamples + wantsExamples)

        assertThat(classifier.predict("payment 12345", "UBER")).isEqualTo(NeedsWants.WANTS)
    }
}
