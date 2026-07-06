package eu.budgetcompanion.app.domain.model

/**
 * A matched inter-account transfer: the same money leaving one owned account ([outgoing], negative
 * amount) and arriving in another ([incoming], positive amount). The two are in different accounts
 * with equal magnitude.
 */
data class TransferPair(
    val outgoing: Transaction,
    val incoming: Transaction,
)

/**
 * A possible transfer pairing that is NOT auto-linked because at least one side has more than one
 * candidate — surfaced for the user to confirm or dismiss. [dayGap] is the absolute difference in
 * days between the two dates (0 = same day).
 */
data class TransferCandidate(
    val outgoing: Transaction,
    val incoming: Transaction,
    val dayGap: Int,
)

/**
 * Outcome of a detection pass: [autoLink] pairs are mutually-unique high-confidence matches safe to
 * link automatically; [ambiguous] candidates need user confirmation.
 */
data class TransferDetectionResult(
    val autoLink: List<TransferPair>,
    val ambiguous: List<TransferCandidate>,
)
