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
 * (today only CAMT.053 XML imports do) and can promote a pair out of "ambiguous" into "auto-link" on
 * top of — never instead of — the existing day-window/exact-amount uniqueness rule.
 */
class DefaultTransferDetector(
    private val tightTimeTolerance: Duration = DEFAULT_TIGHT_TIME_TOLERANCE,
) : TransferDetector {

    // Endpoints reference candidates by list index (not Transaction.id) so degree counting is
    // correct even for unpersisted rows that share the default id.
    private data class Edge(val outIdx: Int, val inIdx: Int, val dayGap: Int, val tightTimeMatch: Boolean)

    override fun detect(transactions: List<Transaction>, windowDays: Int): TransferDetectionResult {
        val candidates = transactions.filter { !it.isTransfer && it.amountCents != 0L }

        val edges = mutableListOf<Edge>()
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
                edges += Edge(outIdx, inIdx, dayGap, tightTimeMatch)
            }
        }

        // Day-based degree: how many candidate edges (within the day window) touch each endpoint —
        // unchanged from the original heuristic.
        val degree = mutableMapOf<Int, Int>()
        for (edge in edges) {
            degree[edge.outIdx] = (degree[edge.outIdx] ?: 0) + 1
            degree[edge.inIdx] = (degree[edge.inIdx] ?: 0) + 1
        }

        // Time-based degree: how many *tight* time-matched edges touch each endpoint. A pair is
        // uniquely resolved by time only if this is exactly 1 on both sides — i.e. no other
        // same-amount candidate for either side is ALSO within the tight tolerance.
        val tightDegree = mutableMapOf<Int, Int>()
        for (edge in edges) {
            if (!edge.tightTimeMatch) continue
            tightDegree[edge.outIdx] = (tightDegree[edge.outIdx] ?: 0) + 1
            tightDegree[edge.inIdx] = (tightDegree[edge.inIdx] ?: 0) + 1
        }

        val autoLink = mutableListOf<TransferPair>()
        val ambiguous = mutableListOf<TransferCandidate>()
        for (edge in edges) {
            val outgoing = candidates[edge.outIdx]
            val incoming = candidates[edge.inIdx]
            val uniqueByDay = degree[edge.outIdx] == 1 && degree[edge.inIdx] == 1
            val uniqueByTightTime = edge.tightTimeMatch &&
                tightDegree[edge.outIdx] == 1 &&
                tightDegree[edge.inIdx] == 1
            if (uniqueByDay || uniqueByTightTime) {
                autoLink += TransferPair(outgoing, incoming)
            } else {
                ambiguous += TransferCandidate(outgoing, incoming, edge.dayGap)
            }
        }

        val sortedAmbiguous = ambiguous.sortedBy { it.dayGap }
        return TransferDetectionResult(autoLink, sortedAmbiguous)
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
