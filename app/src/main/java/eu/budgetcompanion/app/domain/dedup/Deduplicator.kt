package eu.budgetcompanion.app.domain.dedup

import eu.budgetcompanion.app.domain.model.ParsedTransaction

/** A parsed transaction paired with the stable key used to detect duplicates. */
data class KeyedTransaction(
    val transaction: ParsedTransaction,
    val dedupKey: String,
)

/**
 * Computes dedup keys and filters out transactions already present. Two levels of dedup:
 * whole-file (via [fileChecksum]) and per-transaction (via [dedupKey]).
 */
interface Deduplicator {
    /** Stable checksum of the raw file bytes; identical files produce identical checksums. */
    fun fileChecksum(bytes: ByteArray): String

    /** Deterministic key for a single transaction within an account. */
    fun dedupKey(accountId: Long, transaction: ParsedTransaction): String

    /**
     * Assigns keys to [parsed] and returns only the transactions that are neither already in
     * [existingKeys] nor duplicated earlier within this same batch.
     */
    fun selectNew(
        accountId: Long,
        parsed: List<ParsedTransaction>,
        existingKeys: Set<String>,
    ): List<KeyedTransaction>
}
