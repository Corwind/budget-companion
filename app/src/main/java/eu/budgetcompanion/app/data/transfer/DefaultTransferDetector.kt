package eu.budgetcompanion.app.data.transfer

import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.model.TransferCandidate
import eu.budgetcompanion.app.domain.model.TransferDetectionResult
import eu.budgetcompanion.app.domain.model.TransferPair
import eu.budgetcompanion.app.domain.transfer.TransferDetector
import java.time.Duration
import java.time.temporal.ChronoUnit

/**
 * [tightTimeTolerance] is the max absolute gap between two [Transaction.bookedAt] timestamps for a
 * same-amount candidate pair to be considered an instant-SEPA-style match (default 20s, matching
 * typical SEPA Instant settlement). It only applies when BOTH sides carry a real [Transaction.bookedAt]
 * (today only CAMT.053 XML imports do).
 *
 * Matching is a mutual-nearest-neighbor process rather than independent per-edge checks: a candidate
 * pair only auto-links when it is simultaneously the *closest* (tightest time match, then smallest
 * [Edge.dayGap]) remaining option for BOTH its outgoing and incoming side, with no tie. This is what
 * prevents two genuinely-crossed pairs (e.g. two same-amount transfers between the same accounts,
 * where checking each edge in isolation could promote outgoing-1 with incoming-2 and outgoing-2 with
 * incoming-1) from ever being linked inconsistently: a crossed pair can never be each side's *mutual*
 * best. Resolving a pair can also free up a previously-tied neighbor to resolve in a later pass (e.g.
 * a three-way tie where one candidate is removed by an unrelated match elsewhere), so passes repeat
 * until no more progress is made. Whatever is left — genuine ties, or a lone candidate whose only
 * partner was already claimed by a closer match — is surfaced as [TransferDetectionResult.ambiguous]
 * for manual confirmation, or simply left unmatched if nothing remains to compare it against.
 */
class DefaultTransferDetector(
    private val tightTimeTolerance: Duration = DEFAULT_TIGHT_TIME_TOLERANCE,
) : TransferDetector {

    // Endpoints reference candidates by list index (not Transaction.id) so degree counting is
    // correct even for unpersisted rows that share the default id.
    private data class Edge(val outIdx: Int, val inIdx: Int, val dayGap: Int, val tightTimeMatch: Boolean) {
        /**
         * Lower is better: a tight time match beats any day-only match; ties broken by day gap.
         * Encoded as a single comparable Int (tier * 100_000 + dayGap) rather than a Pair, which
         * isn't Comparable.
         */
        val rankKey: Int get() = (if (tightTimeMatch) 0 else 1) * 100_000 + dayGap
    }

    override fun detect(transactions: List<Transaction>, windowDays: Int): TransferDetectionResult {
        val candidates = transactions.filter { !it.isTransfer && it.amountCents != 0L }

        var remaining = mutableListOf<Edge>()
        for (i in candidates.indices) {
            for (j in i + 1 until candidates.size) {
                val a = candidates[i]
                val b = candidates[j]
                if (a.accountId == b.accountId) continue
                if (a.amountCents != -b.amountCents) continue
                val dayGap = ChronoUnit.DAYS.between(a.date, b.date).let { if (it < 0) -it else it }.toInt()
                if (dayGap > windowDays) continue
                val tightTimeMatch = isTightTimeMatch(a, b)
                val (outIdx, inIdx) = if (a.amountCents < 0) i to j else j to i
                remaining += Edge(outIdx, inIdx, dayGap, tightTimeMatch)
            }
        }

        val autoLink = mutableListOf<TransferPair>()

        while (true) {
            val bestByOut = remaining.groupBy { it.outIdx }.mapValues { (_, edges) -> edges.minBy { it.rankKey } }
            val bestByIn = remaining.groupBy { it.inIdx }.mapValues { (_, edges) -> edges.minBy { it.rankKey } }

            fun isUniqueBest(edges: List<Edge>, best: Edge): Boolean =
                edges.count { it.rankKey == best.rankKey } == 1

            val outGroups = remaining.groupBy { it.outIdx }
            val inGroups = remaining.groupBy { it.inIdx }

            val mutualBest = remaining.filter { edge ->
                val outBest = bestByOut[edge.outIdx]!!
                val inBest = bestByIn[edge.inIdx]!!
                edge.rankKey == outBest.rankKey &&
                    edge.rankKey == inBest.rankKey &&
                    isUniqueBest(outGroups[edge.outIdx]!!, outBest) &&
                    isUniqueBest(inGroups[edge.inIdx]!!, inBest)
            }

            if (mutualBest.isEmpty()) break

            val resolvedOut = mutualBest.map { it.outIdx }.toSet()
            val resolvedIn = mutualBest.map { it.inIdx }.toSet()
            mutualBest.forEach { edge -> autoLink += TransferPair(candidates[edge.outIdx], candidates[edge.inIdx]) }
            remaining = remaining.filterNot { it.outIdx in resolvedOut || it.inIdx in resolvedIn }.toMutableList()
        }

        val ambiguous = remaining
            .map { edge -> TransferCandidate(candidates[edge.outIdx], candidates[edge.inIdx], edge.dayGap) }
            .sortedBy { it.dayGap }

        return TransferDetectionResult(autoLink, ambiguous)
    }

    /** True when both sides carry a [Transaction.bookedAt] and their gap is within tolerance (inclusive). */
    private fun isTightTimeMatch(a: Transaction, b: Transaction): Boolean {
        val aTime = a.bookedAt ?: return false
        val bTime = b.bookedAt ?: return false
        val gap = Duration.between(aTime, bTime).abs()
        return gap <= tightTimeTolerance
    }

    companion object {
        val DEFAULT_TIGHT_TIME_TOLERANCE: Duration = Duration.ofSeconds(20)
    }
}
