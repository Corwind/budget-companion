package eu.budgetcompanion.app.domain.usecase

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import org.junit.Test

class SimilarTransactionsTest {

    @Test
    fun stringSimilarity_identicalStrings_isOne() {
        assertThat(stringSimilarity("AMAZON MKTPLACE 1234", "AMAZON MKTPLACE 1234")).isEqualTo(1.0)
    }

    @Test
    fun stringSimilarity_emptyStrings_isOne() {
        assertThat(stringSimilarity("", "")).isEqualTo(1.0)
    }

    @Test
    fun stringSimilarity_wildlyDifferentStrings_isLow() {
        val similarity = stringSimilarity("AMAZON MKTPLACE 1234", "NETFLIX SUBSCRIPTION")
        assertThat(similarity).isLessThan(0.5)
    }

    @Test
    fun stringSimilarity_nearDuplicateMerchantStrings_isAboveNinetyPercent() {
        // Same merchant, order/reference number differing by a single digit.
        val similarity = stringSimilarity("AMAZON MKTPLACE 1234", "AMAZON MKTPLACE 1235")
        assertThat(similarity).isGreaterThan(0.9)
    }

    private fun tx(
        id: Long,
        amountCents: Long,
        rawDescription: String,
        normalizedMerchant: String? = null,
        accountId: Long = 1,
    ) = Transaction(
        id = id,
        accountId = accountId,
        date = LocalDate.of(2026, 1, 1),
        amountCents = amountCents,
        rawDescription = rawDescription,
        normalizedMerchant = normalizedMerchant,
        dedupKey = "dedup-$id",
    )

    @Test
    fun computeSimilarTransactionIds_nearDuplicateMerchantsWithSameAmount_areMatched() {
        val ref = tx(id = 1, amountCents = -1200, rawDescription = "AMAZON MKTPLACE 1234", normalizedMerchant = "AMAZON MKTPLACE 1234")
        val candidate = tx(id = 2, amountCents = -1200, rawDescription = "AMAZON MKTPLACE 1235", normalizedMerchant = "AMAZON MKTPLACE 1235")
        val all = listOf(ref, candidate)

        val similar = computeSimilarTransactionIds(all, listOf(ref.id))

        assertThat(similar).containsExactly(candidate.id)
    }

    @Test
    fun computeSimilarTransactionIds_sameAmountSameAccountButDifferentMerchant_isNotMatched() {
        val ref = tx(id = 1, amountCents = -1200, rawDescription = "Rent payment", accountId = 42)
        val candidate = tx(id = 2, amountCents = -1200, rawDescription = "Grocery store", accountId = 42)
        val all = listOf(ref, candidate)

        val similar = computeSimilarTransactionIds(all, listOf(ref.id))

        assertThat(similar).isEmpty()
    }

    @Test
    fun computeSimilarTransactionIds_exactMerchantMatch_isMatched() {
        val ref = tx(id = 1, amountCents = -500, rawDescription = "raw a", normalizedMerchant = "Netflix")
        val candidate = tx(id = 2, amountCents = -500, rawDescription = "raw b", normalizedMerchant = "Netflix", accountId = 99)
        val all = listOf(ref, candidate)

        val similar = computeSimilarTransactionIds(all, listOf(ref.id))

        assertThat(similar).containsExactly(candidate.id)
    }

    @Test
    fun computeSimilarTransactionIds_differentAmount_isNotMatched() {
        val ref = tx(id = 1, amountCents = -500, rawDescription = "Netflix", normalizedMerchant = "Netflix")
        val candidate = tx(id = 2, amountCents = -600, rawDescription = "Netflix", normalizedMerchant = "Netflix")
        val all = listOf(ref, candidate)

        val similar = computeSimilarTransactionIds(all, listOf(ref.id))

        assertThat(similar).isEmpty()
    }

    @Test
    fun computeSimilarTransactionIds_emptyReferenceIds_returnsEmpty() {
        val tx1 = tx(id = 1, amountCents = -500, rawDescription = "Netflix")
        assertThat(computeSimilarTransactionIds(listOf(tx1), emptyList())).isEmpty()
    }

    @Test
    fun computeSimilarTransactionIds_doesNotIncludeTheReferenceItself() {
        val ref = tx(id = 1, amountCents = -500, rawDescription = "Netflix", normalizedMerchant = "Netflix")
        val similar = computeSimilarTransactionIds(listOf(ref), listOf(ref.id))
        assertThat(similar).isEmpty()
    }
}
