package eu.budgetcompanion.app.ui.viewmodel

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import org.junit.Test

private fun tx(
    normalizedMerchant: String? = null,
    isTransfer: Boolean = false,
    transferPairId: Long? = null,
) = Transaction(
    accountId = 1L,
    date = LocalDate.of(2026, 1, 1),
    amountCents = -100,
    rawDescription = "raw description",
    normalizedMerchant = normalizedMerchant,
    isTransfer = isTransfer,
    transferPairId = transferPairId,
    dedupKey = "key",
)

class TransactionDetailTest {

    @Test
    fun `has merchant returns the merchant regardless of transfer status`() {
        val info = resolveMerchantOrTransferInfo(
            tx(normalizedMerchant = "Grocery Store", isTransfer = true, transferPairId = 5L),
            transferAccountName = "Savings",
        )

        assertThat(info).isEqualTo(MerchantOrTransferInfo("Merchant", "Grocery Store"))
    }

    @Test
    fun `is a transfer with a known paired account returns the other account name`() {
        val info = resolveMerchantOrTransferInfo(
            tx(isTransfer = true, transferPairId = 5L),
            transferAccountName = "Savings",
        )

        assertThat(info).isEqualTo(MerchantOrTransferInfo("Other account", "Savings"))
    }

    @Test
    fun `is a transfer but the pair cannot be resolved falls back to unknown`() {
        val info = resolveMerchantOrTransferInfo(
            tx(isTransfer = true, transferPairId = 5L),
            transferAccountName = null,
        )

        assertThat(info).isEqualTo(MerchantOrTransferInfo("Other account", "Unknown"))
    }

    @Test
    fun `neither a merchant nor a transfer returns not available`() {
        val info = resolveMerchantOrTransferInfo(tx(), transferAccountName = null)

        assertThat(info).isEqualTo(MerchantOrTransferInfo("Merchant", "Not available"))
    }

    @Test
    fun `isTransfer true but null transferPairId is treated as not a transfer`() {
        val info = resolveMerchantOrTransferInfo(
            tx(isTransfer = true, transferPairId = null),
            transferAccountName = "Savings",
        )

        assertThat(info).isEqualTo(MerchantOrTransferInfo("Merchant", "Not available"))
    }
}
