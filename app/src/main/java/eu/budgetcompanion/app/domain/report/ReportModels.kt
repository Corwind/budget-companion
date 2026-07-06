package eu.budgetcompanion.app.domain.report

import eu.budgetcompanion.app.domain.model.CategoryType

/** Scope of a report: a single account, or all accounts when [accountId] is null (global). */
data class ReportScope(val accountId: Long? = null)

/**
 * Aggregated totals for a period, in signed-free minor units (cents, always non-negative magnitudes).
 * Transfers are excluded upstream. [netCents] is income minus spending minus savings.
 */
data class PeriodSummary(
    val incomeCents: Long,
    val spendingCents: Long,
    val savingsCents: Long,
) {
    val netCents: Long get() = incomeCents - spendingCents - savingsCents
}

/** Total spending for one category (or uncategorized when [categoryId] is null). */
data class CategorySpending(
    val categoryId: Long?,
    val categoryName: String,
    val categoryType: CategoryType?,
    val totalCents: Long,
)

/** The necessary vs. unnecessary spending split. */
data class NecessaryBreakdown(
    val necessaryCents: Long,
    val unnecessaryCents: Long,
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
