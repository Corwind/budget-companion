package eu.budgetcompanion.app.data.report

import eu.budgetcompanion.app.domain.filter.matchesAccount
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.report.AnnualSummary
import eu.budgetcompanion.app.domain.report.CategorySpending
import eu.budgetcompanion.app.domain.report.MonthlySummary
import eu.budgetcompanion.app.domain.report.NeedsWantsBreakdown
import eu.budgetcompanion.app.domain.report.PeriodSummary
import eu.budgetcompanion.app.domain.report.ReportScope
import eu.budgetcompanion.app.domain.report.Reporting
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

private const val UNCATEGORIZED_COLOR = "#9E9E9E"

class DefaultReporting(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
) : Reporting {

    private fun scopedTransactions(scope: ReportScope): Flow<List<Transaction>> =
        transactionRepository.observeAllNonTransfer().map { all ->
            all.filter { scope.matchesAccount(it.accountId) && scope.timeframe.contains(it.date) }
        }

    private fun scopedWithCategories(scope: ReportScope): Flow<Pair<List<Transaction>, Map<Long, Category>>> =
        combine(scopedTransactions(scope), categoryRepository.observeAll()) { txs, categories ->
            txs to categories.associateBy { it.id }
        }

    private fun summarize(transactions: List<Transaction>): PeriodSummary {
        var incomeCents = 0L
        var spendingCents = 0L
        for (tx in transactions) {
            when {
                tx.amountCents < 0 -> spendingCents += abs(tx.amountCents)
                tx.amountCents > 0 -> incomeCents += tx.amountCents
            }
        }
        return PeriodSummary(incomeCents = incomeCents, spendingCents = spendingCents)
    }

    private fun abs(value: Long): Long = if (value < 0) -value else value

    override fun periodSummary(scope: ReportScope): Flow<PeriodSummary> =
        scopedTransactions(scope).map { summarize(it) }

    override fun monthlySummaries(scope: ReportScope): Flow<List<MonthlySummary>> =
        scopedTransactions(scope).map { txs ->
            txs.groupBy { it.date.year to it.date.monthValue }
                .map { (key, group) -> MonthlySummary(year = key.first, month = key.second, summary = summarize(group)) }
                .sortedWith(compareByDescending<MonthlySummary> { it.year }.thenByDescending { it.month })
        }

    override fun annualSummaries(scope: ReportScope): Flow<List<AnnualSummary>> =
        scopedTransactions(scope).map { txs ->
            txs.groupBy { it.date.year }
                .map { (year, group) -> AnnualSummary(year = year, summary = summarize(group)) }
                .sortedByDescending { it.year }
        }

    override fun categoryBreakdown(scope: ReportScope): Flow<List<CategorySpending>> =
        scopedWithCategories(scope).map { (txs, categoriesById) ->
            txs.filter { it.amountCents < 0 }
                // Normalize a dangling id (category since deleted) to null so it merges into the
                // single Uncategorized bucket rather than forming a mislabeled separate one.
                .groupBy { tx -> tx.categoryId?.takeIf { categoriesById.containsKey(it) } }
                .map { (categoryId, group) ->
                    val category = categoryId?.let { categoriesById[it] }
                    CategorySpending(
                        categoryId = categoryId,
                        categoryName = category?.name ?: "Uncategorized",
                        categoryColor = category?.color ?: UNCATEGORIZED_COLOR,
                        totalCents = group.sumOf { abs(it.amountCents) },
                    )
                }
                .sortedByDescending { it.totalCents }
        }

    override fun needsWantsBreakdown(scope: ReportScope): Flow<NeedsWantsBreakdown> =
        scopedTransactions(scope).map { txs ->
            var needsCents = 0L
            var wantsCents = 0L
            var untaggedCents = 0L
            for (tx in txs.filter { it.amountCents < 0 }) {
                val amount = abs(tx.amountCents)
                when (tx.needsWantsTag) {
                    NeedsWants.NEEDS -> needsCents += amount
                    NeedsWants.WANTS -> wantsCents += amount
                    null -> untaggedCents += amount
                }
            }
            NeedsWantsBreakdown(needsCents = needsCents, wantsCents = wantsCents, untaggedCents = untaggedCents)
        }
}
