package eu.budgetcompanion.app.domain.model

import java.time.LocalDate
import java.time.LocalDateTime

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
    /** Precise booking date-time, when the source format carries one (e.g. CAMT.053 DtTm). Null for
     *  formats with day-only precision (essentially all CSV bank exports). */
    val bookedAt: LocalDateTime? = null,
    /** True once a user has explicitly chosen this transaction's category — automatic (re-)categorization must never override it. */
    val categoryManuallySet: Boolean = false,
    /** True once a user has explicitly chosen this transaction's needs/wants tag — automatic classification must never override it. */
    val needsWantsManuallySet: Boolean = false,
)

enum class NeedsWants {
    NEEDS,
    WANTS,
}
