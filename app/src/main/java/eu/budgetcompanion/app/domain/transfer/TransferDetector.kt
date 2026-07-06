package eu.budgetcompanion.app.domain.transfer

import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.model.TransferDetectionResult

/**
 * Finds inter-account transfer pairs among [transactions]. A candidate pairing requires: different
 * accounts, opposite-sign amounts of equal magnitude (non-zero), and dates within [windowDays].
 * A pairing is auto-linkable only when it is mutually unique (each side has exactly one candidate);
 * anything else is returned as ambiguous for user confirmation. Pure and deterministic.
 */
interface TransferDetector {
    fun detect(transactions: List<Transaction>, windowDays: Int): TransferDetectionResult
}
