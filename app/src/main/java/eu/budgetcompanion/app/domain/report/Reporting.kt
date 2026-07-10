package eu.budgetcompanion.app.domain.report

import kotlinx.coroutines.flow.Flow

/**
 * Reactive aggregation queries behind the views. Implementations operate over non-transfer
 * transactions (transfers never count as spending or income), classifying income vs. spending by
 * amount sign. All amounts are returned as non-negative magnitudes. Every stream re-emits whenever
 * the underlying transactions or categories change, so reports stay live as the user (re)categorizes.
 */
interface Reporting {
    /** All-time totals for the scope. */
    fun periodSummary(scope: ReportScope): Flow<PeriodSummary>

    /** Totals grouped by calendar month, most recent first. */
    fun monthlySummaries(scope: ReportScope): Flow<List<MonthlySummary>>

    /** Totals grouped by calendar year, most recent first. */
    fun annualSummaries(scope: ReportScope): Flow<List<AnnualSummary>>

    /** Spending per category, largest first. */
    fun categoryBreakdown(scope: ReportScope): Flow<List<CategorySpending>>

    /** The needs vs. wants spending split. */
    fun needsWantsBreakdown(scope: ReportScope): Flow<NeedsWantsBreakdown>
}
