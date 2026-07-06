package eu.budgetcompanion.app.domain.report

/**
 * Aggregation queries behind the views. Implementations operate over non-transfer transactions
 * (transfers never count as spending or income) and classify each by its category type, falling
 * back to the amount sign when uncategorized. All amounts are returned as non-negative magnitudes.
 */
interface Reporting {
    /** All-time totals for the scope. */
    suspend fun periodSummary(scope: ReportScope): PeriodSummary

    /** Totals grouped by calendar month, most recent first. */
    suspend fun monthlySummaries(scope: ReportScope): List<MonthlySummary>

    /** Totals grouped by calendar year, most recent first. */
    suspend fun annualSummaries(scope: ReportScope): List<AnnualSummary>

    /** Spending per category, largest first. */
    suspend fun categoryBreakdown(scope: ReportScope): List<CategorySpending>

    /** The necessary vs. unnecessary spending split. */
    suspend fun necessaryBreakdown(scope: ReportScope): NecessaryBreakdown
}
