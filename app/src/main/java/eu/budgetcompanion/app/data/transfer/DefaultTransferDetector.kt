package eu.budgetcompanion.app.data.transfer

import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.model.TransferCandidate
import eu.budgetcompanion.app.domain.model.TransferDetectionResult
import eu.budgetcompanion.app.domain.model.TransferPair
import eu.budgetcompanion.app.domain.transfer.TransferDetector
import java.time.temporal.ChronoUnit

class DefaultTransferDetector : TransferDetector {

    // Endpoints reference candidates by list index (not Transaction.id) so degree counting is
    // correct even for unpersisted rows that share the default id.
    private data class Edge(val outIdx: Int, val inIdx: Int, val dayGap: Int)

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
                val (outIdx, inIdx) = if (a.amountCents < 0) i to j else j to i
                edges += Edge(outIdx, inIdx, dayGap)
            }
        }

        val degree = mutableMapOf<Int, Int>()
        for (edge in edges) {
            degree[edge.outIdx] = (degree[edge.outIdx] ?: 0) + 1
            degree[edge.inIdx] = (degree[edge.inIdx] ?: 0) + 1
        }

        val autoLink = mutableListOf<TransferPair>()
        val ambiguous = mutableListOf<TransferCandidate>()
        for (edge in edges) {
            val outgoing = candidates[edge.outIdx]
            val incoming = candidates[edge.inIdx]
            val unique = degree[edge.outIdx] == 1 && degree[edge.inIdx] == 1
            if (unique) {
                autoLink += TransferPair(outgoing, incoming)
            } else {
                ambiguous += TransferCandidate(outgoing, incoming, edge.dayGap)
            }
        }

        val sortedAmbiguous = ambiguous.sortedBy { it.dayGap }
        return TransferDetectionResult(autoLink, sortedAmbiguous)
    }
}
