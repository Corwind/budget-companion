package eu.budgetcompanion.app.data.classify

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Test

private var nextDedupKey = 0

private fun tx(description: String, tag: NeedsWants?, amountCents: Long = -100L) = Transaction(
    accountId = 1L,
    date = LocalDate.of(2026, 1, 1),
    amountCents = amountCents,
    rawDescription = description,
    needsWantsTag = tag,
    dedupKey = "$description-${nextDedupKey++}",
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

        assertThat(classifier.predict("SNCF TRAIN TICKET 99", null, -100L)).isEqualTo(NeedsWants.NEEDS)
        assertThat(classifier.predict("UBER TRIP 999", null, -100L)).isEqualTo(NeedsWants.WANTS)
    }

    @Test
    fun `returns null for wildly unrelated unseen text`() = runTest {
        val classifier = NaiveBayesNeedsWantsClassifier()
        classifier.train(needsExamples + wantsExamples)

        assertThat(classifier.predict("ZZZQQQXXX NONSENSE TOKEN", null, -100L)).isNull()
    }

    @Test
    fun `returns null below the minimum training example count`() = runTest {
        val classifier = NaiveBayesNeedsWantsClassifier()
        classifier.train(needsExamples.take(2))

        assertThat(classifier.predict("SNCF TRAIN TICKET 99", null, -100L)).isNull()
    }

    @Test
    fun `returns null when never trained`() {
        val classifier = NaiveBayesNeedsWantsClassifier()

        assertThat(classifier.predict("SNCF TRAIN TICKET 99", null, -100L)).isNull()
    }

    @Test
    fun `ignores transactions without a manual needs-wants tag when training`() = runTest {
        val classifier = NaiveBayesNeedsWantsClassifier()
        val untagged = listOf(
            tx("A", null), tx("B", null), tx("C", null), tx("D", null), tx("E", null),
        )
        classifier.train(untagged)

        assertThat(classifier.predict("A", null, -100L)).isNull()
    }

    @Test
    fun `retraining picks up newly tagged transactions with no caching of the old model`() = runTest {
        val classifier = NaiveBayesNeedsWantsClassifier()
        classifier.train(needsExamples)
        assertThat(classifier.predict("UBER TRIP 999", null, -100L)).isNull()

        classifier.train(needsExamples + wantsExamples)

        assertThat(classifier.predict("UBER TRIP 999", null, -100L)).isEqualTo(NeedsWants.WANTS)
    }

    @Test
    fun `merchant text also contributes to classification`() = runTest {
        val classifier = NaiveBayesNeedsWantsClassifier()
        classifier.train(needsExamples + wantsExamples)

        assertThat(classifier.predict("payment 12345", "UBER", -100L)).isEqualTo(NeedsWants.WANTS)
    }

    @Test
    fun `amount bucket lets identical-amount transactions be tagged when text alone is ambiguous`() = runTest {
        val needsAtLowAmount = List(5) { tx("RECURRING PAYMENT", NeedsWants.NEEDS, amountCents = -999L) }
        val wantsAtHighAmount = List(5) { tx("RECURRING PAYMENT", NeedsWants.WANTS, amountCents = -2499L) }
        val classifier = NaiveBayesNeedsWantsClassifier()
        classifier.train(needsAtLowAmount + wantsAtHighAmount)

        assertThat(classifier.predict("RECURRING PAYMENT", null, -999L)).isEqualTo(NeedsWants.NEEDS)
        assertThat(classifier.predict("RECURRING PAYMENT", null, -2499L)).isEqualTo(NeedsWants.WANTS)
    }
}
