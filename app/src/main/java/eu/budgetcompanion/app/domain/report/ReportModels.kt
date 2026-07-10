package eu.budgetcompanion.app.domain.report

import eu.budgetcompanion.app.domain.filter.SharedFilter

/** Reports speak the same account+timeframe scope as the shared filter (Transactions/Reports). */
typealias ReportScope = SharedFilter

/**
 * Aggregated totals for a period, in signed-free minor units (cents, always non-negative magnitudes).
 * Transfers are excluded upstream. Income/spending are derived from each transaction's amount sign.
 */
data class PeriodSummary(
    val incomeCents: Long,
    val spendingCents: Long,
) {
    val netCents: Long get() = incomeCents - spendingCents
}

/** Total spending for one category (or uncategorized when [categoryId] is null), with its display color. */
data class CategorySpending(
    val categoryId: Long?,
    val categoryName: String,
    val categoryColor: String,
    val totalCents: Long,
)

/** The needs vs. wants spending split — an independent per-transaction tag, unrelated to category. */
data class NeedsWantsBreakdown(
    val needsCents: Long,
    val wantsCents: Long,
    val untaggedCents: Long,
)

/** A [PeriodSummary] for one calendar month. */
data class MonthlySummary(
    val year: Int,
    val month: Int,
    val summary: PeriodSummary,
)

/** A [PeriodSummary] for one calendar year. */
data class AnnualSummary(
    val year: Int,
    val summary: PeriodSummary,
)
