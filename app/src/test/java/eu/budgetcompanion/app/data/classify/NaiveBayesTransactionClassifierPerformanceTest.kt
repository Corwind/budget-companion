package eu.budgetcompanion.app.data.classify

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import kotlin.system.measureTimeMillis
import org.junit.Test

class NaiveBayesTransactionClassifierPerformanceTest {

    @Test
    fun `train and predict complete quickly over a few thousand synthetic transactions`() = runTest {
        val merchants = listOf("CARREFOUR", "UBER", "SNCF", "MONOPRIX", "AMAZON", "NETFLIX")
        val transactions = (1..5_000).map { i ->
            val merchant = merchants[i % merchants.size]
            Transaction(
                id = i.toLong(),
                accountId = 1L,
                date = LocalDate.of(2026, 1, 1),
                amountCents = -100L,
                rawDescription = "$merchant PURCHASE $i",
                categoryId = (i % merchants.size).toLong() + 1,
                dedupKey = "key$i",
            )
        }
        val classifier = NaiveBayesTransactionClassifier()

        val elapsedMs = measureTimeMillis {
            classifier.train(transactions)
            repeat(1_000) { i ->
                classifier.predict("${merchants[i % merchants.size]} PURCHASE ${i + 10_000}", null, -100L)
            }
        }

        assertThat(elapsedMs).isLessThan(5_000L)
    }
}
