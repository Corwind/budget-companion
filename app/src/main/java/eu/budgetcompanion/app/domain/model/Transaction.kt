package eu.budgetcompanion.app.domain.model

import java.time.LocalDate

/**
 * A single ledger entry. [amountCents] is signed minor units (cents): negative = money out,
 * positive = money in. Monetary values are stored as integers to avoid floating-point error.
 */
data class Transaction(
    val id: Long = 0,
    val accountId: Long,
    val date: LocalDate,
    val amountCents: Long,
    val rawDescription: String,
    val normalizedMerchant: String? = null,
    val categoryId: Long? = null,
    /** Independent of category — e.g. an Uber ride ("Transport", WANTS) vs. a transit pass ("Transport", NEEDS). */
    val needsWantsTag: NeedsWants? = null,
    val isTransfer: Boolean = false,
    val transferPairId: Long? = null,
    val sourceBatchId: Long? = null,
    /** Stable key used to detect duplicate imports of the same transaction. */
    val dedupKey: String,
)

enum class NeedsWants {
    NEEDS,
    WANTS,
}
