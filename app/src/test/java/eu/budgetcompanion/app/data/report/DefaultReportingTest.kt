package eu.budgetcompanion.app.data.report

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.CategoryType
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import eu.budgetcompanion.app.domain.report.ReportScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDate

private class FakeTransactionRepository(private val transactions: List<Transaction>) : TransactionRepository {
    override suspend fun insertAll(transactions: List<Transaction>): List<Long> = emptyList()
    override suspend fun getByAccount(accountId: Long): List<Transaction> =
        transactions.filter { it.accountId == accountId }
    override fun observeByAccount(accountId: Long): Flow<List<Transaction>> = flowOf(emptyList())
    override suspend fun existingDedupKeys(accountId: Long): Set<String> = emptySet()
    override suspend fun getUncategorized(accountId: Long): List<Transaction> = emptyList()
    override suspend fun updateCategorization(id: Long, categoryId: Long?, normalizedMerchant: String?) {}
    override suspend fun getAllNonTransfer(): List<Transaction> = transactions.filter { !it.isTransfer }
    override suspend fun linkTransfer(idA: Long, idB: Long) {}
}

private class FakeCategoryRepository(private val categories: List<Category>) : CategoryRepository {
    override suspend fun upsert(category: Category): Long = category.id
    override suspend fun getById(id: Long): Category? = categories.find { it.id == id }
    override suspend fun getAll(): List<Category> = categories
    override fun observeAll(): Flow<List<Category>> = flowOf(categories)
    override suspend fun delete(id: Long) {}
    override suspend fun count(): Int = categories.size
}

class DefaultReportingTest {

    private val salary = Category(id = 1, name = "Salary", type = CategoryType.INCOME)
    private val rent = Category(id = 2, name = "Rent", type = CategoryType.NECESSARY)
    private val fun_ = Category(id = 3, name = "Fun", type = CategoryType.UNNECESSARY)
    private val savings = Category(id = 4, name = "Savings", type = CategoryType.SAVINGS)
    private val transferCategory = Category(id = 5, name = "Transfer", type = CategoryType.TRANSFER)

    private fun tx(
        id: Long,
        accountId: Long = 1,
        date: LocalDate = LocalDate.of(2024, 1, 1),
        amountCents: Long,
        categoryId: Long? = null,
        isTransfer: Boolean = false,
    ) = Transaction(
        id = id,
        accountId = accountId,
        date = date,
        amountCents = amountCents,
        rawDescription = "tx-$id",
        dedupKey = "dedup-$id",
        categoryId = categoryId,
        isTransfer = isTransfer,
    )

    private fun reporting(transactions: List<Transaction>, categories: List<Category> = listOf(salary, rent, fun_, savings, transferCategory)) =
        DefaultReporting(FakeTransactionRepository(transactions), FakeCategoryRepository(categories))

    @Test
    fun `empty data yields zeros and empty lists`() = runTest {
        val r = reporting(emptyList())

        assertThat(r.periodSummary(ReportScope())).isEqualTo(PeriodSummaryZero)
        assertThat(r.monthlySummaries(ReportScope())).isEmpty()
        assertThat(r.annualSummaries(ReportScope())).isEmpty()
        assertThat(r.categoryBreakdown(ReportScope())).isEmpty()
        assertThat(r.necessaryBreakdown(ReportScope()).necessaryCents).isEqualTo(0L)
        assertThat(r.necessaryBreakdown(ReportScope()).unnecessaryCents).isEqualTo(0L)
    }

    @Test
    fun `each category type buckets correctly and magnitudes are absolute`() = runTest {
        val txs = listOf(
            tx(1, amountCents = 300_00, categoryId = salary.id),
            tx(2, amountCents = -100_00, categoryId = rent.id),
            tx(3, amountCents = -50_00, categoryId = fun_.id),
            tx(4, amountCents = -20_00, categoryId = savings.id),
        )
        val summary = reporting(txs).periodSummary(ReportScope())

        assertThat(summary.incomeCents).isEqualTo(300_00L)
        assertThat(summary.spendingCents).isEqualTo(150_00L)
        assertThat(summary.savingsCents).isEqualTo(20_00L)
        assertThat(summary.netCents).isEqualTo(300_00L - 150_00L - 20_00L)
    }

    @Test
    fun `transfer type category is skipped`() = runTest {
        val txs = listOf(
            tx(1, amountCents = -75_00, categoryId = transferCategory.id),
            tx(2, amountCents = 100_00, categoryId = salary.id),
        )
        val summary = reporting(txs).periodSummary(ReportScope())

        assertThat(summary.incomeCents).isEqualTo(100_00L)
        assertThat(summary.spendingCents).isEqualTo(0L)
        assertThat(summary.savingsCents).isEqualTo(0L)
    }

    @Test
    fun `uncategorized falls back to sign of amount`() = runTest {
        val txs = listOf(
            tx(1, amountCents = -40_00, categoryId = null),
            tx(2, amountCents = 60_00, categoryId = null),
            tx(3, amountCents = 0L, categoryId = null),
        )
        val summary = reporting(txs).periodSummary(ReportScope())

        assertThat(summary.spendingCents).isEqualTo(40_00L)
        assertThat(summary.incomeCents).isEqualTo(60_00L)
    }

    @Test
    fun `unknown category id is treated as uncategorized`() = runTest {
        val txs = listOf(tx(1, amountCents = -40_00, categoryId = 999L))
        val summary = reporting(txs).periodSummary(ReportScope())

        assertThat(summary.spendingCents).isEqualTo(40_00L)
    }

    @Test
    fun `monthly summaries group and sort by year then month descending`() = runTest {
        val txs = listOf(
            tx(1, date = LocalDate.of(2023, 12, 15), amountCents = -10_00, categoryId = rent.id),
            tx(2, date = LocalDate.of(2024, 1, 5), amountCents = -20_00, categoryId = rent.id),
            tx(3, date = LocalDate.of(2024, 1, 20), amountCents = -5_00, categoryId = rent.id),
            tx(4, date = LocalDate.of(2024, 2, 1), amountCents = -1_00, categoryId = rent.id),
        )
        val summaries = reporting(txs).monthlySummaries(ReportScope())

        assertThat(summaries).hasSize(3)
        assertThat(summaries.map { it.year to it.month }).containsExactly(
            2024 to 2, 2024 to 1, 2023 to 12,
        ).inOrder()
        val jan2024 = summaries.first { it.year == 2024 && it.month == 1 }
        assertThat(jan2024.summary.spendingCents).isEqualTo(25_00L)
    }

    @Test
    fun `annual summaries group and sort by year descending`() = runTest {
        val txs = listOf(
            tx(1, date = LocalDate.of(2022, 6, 1), amountCents = -10_00, categoryId = rent.id),
            tx(2, date = LocalDate.of(2023, 3, 1), amountCents = -20_00, categoryId = rent.id),
            tx(3, date = LocalDate.of(2023, 11, 1), amountCents = -5_00, categoryId = rent.id),
        )
        val summaries = reporting(txs).annualSummaries(ReportScope())

        assertThat(summaries.map { it.year }).containsExactly(2023, 2022).inOrder()
        assertThat(summaries.first { it.year == 2023 }.summary.spendingCents).isEqualTo(25_00L)
    }

    @Test
    fun `category breakdown groups spending only and sorts descending including uncategorized bucket`() = runTest {
        val txs = listOf(
            tx(1, amountCents = -10_00, categoryId = rent.id),
            tx(2, amountCents = -30_00, categoryId = rent.id),
            tx(3, amountCents = -50_00, categoryId = fun_.id),
            tx(4, amountCents = -100_00, categoryId = null),
            tx(5, amountCents = 500_00, categoryId = salary.id),
            tx(6, amountCents = 200_00, categoryId = null),
        )
        val breakdown = reporting(txs).categoryBreakdown(ReportScope())

        assertThat(breakdown.map { it.categoryName }).containsExactly(
            "Uncategorized", "Fun", "Rent",
        ).inOrder()
        assertThat(breakdown.first { it.categoryName == "Uncategorized" }.totalCents).isEqualTo(100_00L)
        assertThat(breakdown.first { it.categoryName == "Uncategorized" }.categoryId).isNull()
        assertThat(breakdown.first { it.categoryName == "Rent" }.totalCents).isEqualTo(40_00L)
    }

    @Test
    fun `necessary vs unnecessary breakdown sums only those category types`() = runTest {
        val txs = listOf(
            tx(1, amountCents = -10_00, categoryId = rent.id),
            tx(2, amountCents = -20_00, categoryId = rent.id),
            tx(3, amountCents = -5_00, categoryId = fun_.id),
            tx(4, amountCents = -100_00, categoryId = null),
            tx(5, amountCents = 300_00, categoryId = salary.id),
        )
        val breakdown = reporting(txs).necessaryBreakdown(ReportScope())

        assertThat(breakdown.necessaryCents).isEqualTo(30_00L)
        assertThat(breakdown.unnecessaryCents).isEqualTo(5_00L)
    }

    @Test
    fun `scope filters by account, global scope includes all accounts`() = runTest {
        val txs = listOf(
            tx(1, accountId = 1, amountCents = -10_00, categoryId = rent.id),
            tx(2, accountId = 2, amountCents = -20_00, categoryId = rent.id),
        )
        val r = reporting(txs)

        val account1Summary = r.periodSummary(ReportScope(accountId = 1))
        assertThat(account1Summary.spendingCents).isEqualTo(10_00L)

        val globalSummary = r.periodSummary(ReportScope())
        assertThat(globalSummary.spendingCents).isEqualTo(30_00L)
    }

    @Test
    fun `isTransfer transactions are excluded from getAllNonTransfer regardless of category`() = runTest {
        val txs = listOf(
            tx(1, amountCents = -50_00, categoryId = rent.id, isTransfer = true),
            tx(2, amountCents = -10_00, categoryId = rent.id),
        )
        val summary = reporting(txs).periodSummary(ReportScope())

        assertThat(summary.spendingCents).isEqualTo(10_00L)
    }

    @Test
    fun `categoryBreakdown merges a dangling category id into the single uncategorized bucket`() = runTest {
        // categoryId 999 no longer exists (category deleted); a truly-null one is also uncategorized.
        val reporting = DefaultReporting(
            FakeTransactionRepository(
                listOf(
                    tx(id = 1, amountCents = -10_00L, categoryId = 999),
                    tx(id = 2, amountCents = -5_00L, categoryId = null),
                ),
            ),
            FakeCategoryRepository(listOf(salary, rent, fun_, savings)),
        )

        val breakdown = reporting.categoryBreakdown(ReportScope())

        assertThat(breakdown).hasSize(1)
        assertThat(breakdown.single().categoryId).isNull()
        assertThat(breakdown.single().categoryName).isEqualTo("Uncategorized")
        assertThat(breakdown.single().totalCents).isEqualTo(15_00L)
    }

    companion object {
        private val PeriodSummaryZero = eu.budgetcompanion.app.domain.report.PeriodSummary(0L, 0L, 0L)
    }
}
