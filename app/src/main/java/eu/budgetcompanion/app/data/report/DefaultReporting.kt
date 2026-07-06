package eu.budgetcompanion.app.data.report

import eu.budgetcompanion.app.domain.model.CategoryType
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.report.AnnualSummary
import eu.budgetcompanion.app.domain.report.CategorySpending
import eu.budgetcompanion.app.domain.report.MonthlySummary
import eu.budgetcompanion.app.domain.report.NecessaryBreakdown
import eu.budgetcompanion.app.domain.report.PeriodSummary
import eu.budgetcompanion.app.domain.report.ReportScope
import eu.budgetcompanion.app.domain.report.Reporting
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository

class DefaultReporting(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
) : Reporting {

    private suspend fun scopedTransactions(scope: ReportScope): List<Transaction> {
        val all = transactionRepository.getAllNonTransfer()
        return if (scope.accountId != null) all.filter { it.accountId == scope.accountId } else all
    }

    private fun summarize(transactions: List<Transaction>, categoriesById: Map<Long, CategoryType>): PeriodSummary {
        var incomeCents = 0L
        var spendingCents = 0L
        var savingsCents = 0L
        for (tx in transactions) {
            val type = tx.categoryId?.let { categoriesById[it] }
            when (type) {
                CategoryType.INCOME -> incomeCents += abs(tx.amountCents)
                CategoryType.SAVINGS -> savingsCents += abs(tx.amountCents)
                CategoryType.NECESSARY, CategoryType.UNNECESSARY -> spendingCents += abs(tx.amountCents)
                CategoryType.TRANSFER -> {}
                null -> when {
                    tx.amountCents < 0 -> spendingCents += abs(tx.amountCents)
                    tx.amountCents > 0 -> incomeCents += tx.amountCents
                }
            }
        }
        return PeriodSummary(incomeCents = incomeCents, spendingCents = spendingCents, savingsCents = savingsCents)
    }

    private fun abs(value: Long): Long = if (value < 0) -value else value

    private suspend fun categoriesById(): Map<Long, CategoryType> =
        categoryRepository.getAll().associate { it.id to it.type }

    override suspend fun periodSummary(scope: ReportScope): PeriodSummary {
        val categories = categoriesById()
        return summarize(scopedTransactions(scope), categories)
    }

    override suspend fun monthlySummaries(scope: ReportScope): List<MonthlySummary> {
        val categories = categoriesById()
        return scopedTransactions(scope)
            .groupBy { it.date.year to it.date.monthValue }
            .map { (key, txs) -> MonthlySummary(year = key.first, month = key.second, summary = summarize(txs, categories)) }
            .sortedWith(compareByDescending<MonthlySummary> { it.year }.thenByDescending { it.month })
    }

    override suspend fun annualSummaries(scope: ReportScope): List<AnnualSummary> {
        val categories = categoriesById()
        return scopedTransactions(scope)
            .groupBy { it.date.year }
            .map { (year, txs) -> AnnualSummary(year = year, summary = summarize(txs, categories)) }
            .sortedByDescending { it.year }
    }

    override suspend fun categoryBreakdown(scope: ReportScope): List<CategorySpending> {
        val categoriesById = categoryRepository.getAll().associateBy { it.id }
        val spendingTxs = scopedTransactions(scope).filter { tx ->
            val category = tx.categoryId?.let { categoriesById[it] }
            when {
                category != null -> category.type == CategoryType.NECESSARY || category.type == CategoryType.UNNECESSARY
                else -> tx.amountCents < 0
            }
        }
        return spendingTxs
            // Normalize a dangling id (category since deleted) to null so it merges into the
            // single Uncategorized bucket rather than forming a mislabeled separate one.
            .groupBy { tx -> tx.categoryId?.takeIf { categoriesById.containsKey(it) } }
            .map { (categoryId, txs) ->
                val category = categoryId?.let { categoriesById[it] }
                CategorySpending(
                    categoryId = categoryId,
                    categoryName = category?.name ?: "Uncategorized",
                    categoryType = category?.type,
                    totalCents = txs.sumOf { abs(it.amountCents) },
                )
            }
            .sortedByDescending { it.totalCents }
    }

    override suspend fun necessaryBreakdown(scope: ReportScope): NecessaryBreakdown {
        val categoriesById = categoryRepository.getAll().associateBy { it.id }
        var necessaryCents = 0L
        var unnecessaryCents = 0L
        for (tx in scopedTransactions(scope)) {
            when (tx.categoryId?.let { categoriesById[it] }?.type) {
                CategoryType.NECESSARY -> necessaryCents += abs(tx.amountCents)
                CategoryType.UNNECESSARY -> unnecessaryCents += abs(tx.amountCents)
                else -> {}
            }
        }
        return NecessaryBreakdown(necessaryCents = necessaryCents, unnecessaryCents = unnecessaryCents)
    }
}
