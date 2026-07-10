package eu.budgetcompanion.app.data.report

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import eu.budgetcompanion.app.domain.report.PeriodSummary
import eu.budgetcompanion.app.domain.report.ReportScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDate

private class FakeTransactionRepository(initial: List<Transaction>) : TransactionRepository {
    val transactions = MutableStateFlow(initial)
    override suspend fun insertAll(transactions: List<Transaction>): List<Long> = emptyList()
    override suspend fun getByAccount(accountId: Long): List<Transaction> =
        transactions.value.filter { it.accountId == accountId }
    override suspend fun getById(id: Long): Transaction? = transactions.value.firstOrNull { it.id == id }
    override fun observeByAccount(accountId: Long): Flow<List<Transaction>> = flowOf(emptyList())
    override suspend fun existingDedupKeys(accountId: Long): Set<String> = emptySet()
    override suspend fun getUncategorized(accountId: Long): List<Transaction> = emptyList()
    override suspend fun getAutoCategorizable(accountId: Long): List<Transaction> = emptyList()
    override suspend fun getAllCategorized(): List<Transaction> = transactions.value.filter { it.categoryId != null }
    override suspend fun getAllNeedsWantsTagged(): List<Transaction> = transactions.value.filter { it.needsWantsTag != null }
    override suspend fun updateCategorization(id: Long, categoryId: Long?, normalizedMerchant: String?) {}
    override suspend fun getAllNonTransfer(): List<Transaction> = transactions.value.filter { !it.isTransfer }
    override fun observeAllNonTransfer(): Flow<List<Transaction>> =
        transactions.map { list -> list.filter { !it.isTransfer } }
    override suspend fun linkTransfer(idA: Long, idB: Long) {}
    override suspend fun bulkSetCategory(ids: List<Long>, categoryId: Long?) {}
    override suspend fun setNeedsWantsTag(id: Long, tag: NeedsWants?, manuallySet: Boolean) {}
    override suspend fun clearCategory(categoryId: Long) {}
    override suspend fun findSimilarTransactionIds(referenceIds: List<Long>): List<Long> = emptyList()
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

    private val salary = Category(id = 1, name = "Salary", color = "#111111")
    private val rent = Category(id = 2, name = "Rent", color = "#222222")
    private val fun_ = Category(id = 3, name = "Fun", color = "#333333")
    private val savings = Category(id = 4, name = "Savings", color = "#444444")

    private fun tx(
        id: Long,
        accountId: Long = 1,
        date: LocalDate = LocalDate.of(2024, 1, 1),
        amountCents: Long,
        categoryId: Long? = null,
        needsWantsTag: NeedsWants? = null,
        isTransfer: Boolean = false,
    ) = Transaction(
        id = id,
        accountId = accountId,
        date = date,
        amountCents = amountCents,
        rawDescription = "tx-$id",
        dedupKey = "dedup-$id",
        categoryId = categoryId,
        needsWantsTag = needsWantsTag,
        isTransfer = isTransfer,
    )

    private fun reporting(transactions: List<Transaction>, categories: List<Category> = listOf(salary, rent, fun_, savings)) =
        DefaultReporting(FakeTransactionRepository(transactions), FakeCategoryRepository(categories))

    @Test
    fun `empty data yields zeros and empty lists`() = runTest {
        val r = reporting(emptyList())

        assertThat(r.periodSummary(ReportScope()).first()).isEqualTo(PeriodSummary(0L, 0L))
        assertThat(r.monthlySummaries(ReportScope()).first()).isEmpty()
        assertThat(r.annualSummaries(ReportScope()).first()).isEmpty()
        assertThat(r.categoryBreakdown(ReportScope()).first()).isEmpty()
        val breakdown = r.needsWantsBreakdown(ReportScope()).first()
        assertThat(breakdown.needsCents).isEqualTo(0L)
        assertThat(breakdown.wantsCents).isEqualTo(0L)
        assertThat(breakdown.untaggedCents).isEqualTo(0L)
    }

    @Test
    fun `income and spending are derived purely from amount sign, category is irrelevant`() = runTest {
        val txs = listOf(
            tx(1, amountCents = 300_00, categoryId = salary.id),
            tx(2, amountCents = -100_00, categoryId = rent.id),
            tx(3, amountCents = -50_00, categoryId = fun_.id),
            tx(4, amountCents = -20_00, categoryId = savings.id),
        )
        val summary = reporting(txs).periodSummary(ReportScope()).first()

        assertThat(summary.incomeCents).isEqualTo(300_00L)
        assertThat(summary.spendingCents).isEqualTo(170_00L)
        assertThat(summary.netCents).isEqualTo(300_00L - 170_00L)
    }

    @Test
    fun `uncategorized falls back to sign of amount`() = runTest {
        val txs = listOf(
            tx(1, amountCents = -40_00, categoryId = null),
            tx(2, amountCents = 60_00, categoryId = null),
            tx(3, amountCents = 0L, categoryId = null),
        )
        val summary = reporting(txs).periodSummary(ReportScope()).first()

        assertThat(summary.spendingCents).isEqualTo(40_00L)
        assertThat(summary.incomeCents).isEqualTo(60_00L)
    }

    @Test
    fun `unknown category id does not affect the sign-based summary`() = runTest {
        val txs = listOf(tx(1, amountCents = -40_00, categoryId = 999L))
        val summary = reporting(txs).periodSummary(ReportScope()).first()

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
        val summaries = reporting(txs).monthlySummaries(ReportScope()).first()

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
        val summaries = reporting(txs).annualSummaries(ReportScope()).first()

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
        val breakdown = reporting(txs).categoryBreakdown(ReportScope()).first()

        assertThat(breakdown.map { it.categoryName }).containsExactly(
            "Uncategorized", "Fun", "Rent",
        ).inOrder()
        val uncategorized = breakdown.first { it.categoryName == "Uncategorized" }
        assertThat(uncategorized.totalCents).isEqualTo(100_00L)
        assertThat(uncategorized.categoryId).isNull()
        assertThat(uncategorized.categoryColor).isEqualTo("#9E9E9E")
        val rentSpending = breakdown.first { it.categoryName == "Rent" }
        assertThat(rentSpending.totalCents).isEqualTo(40_00L)
        assertThat(rentSpending.categoryColor).isEqualTo(rent.color)
    }

    @Test
    fun `needs vs wants breakdown is independent of category and sums untagged separately`() = runTest {
        val txs = listOf(
            tx(1, amountCents = -10_00, categoryId = rent.id, needsWantsTag = NeedsWants.NEEDS),
            tx(2, amountCents = -20_00, categoryId = rent.id, needsWantsTag = NeedsWants.NEEDS),
            tx(3, amountCents = -5_00, categoryId = rent.id, needsWantsTag = NeedsWants.WANTS),
            tx(4, amountCents = -100_00, categoryId = null, needsWantsTag = null),
            tx(5, amountCents = 300_00, categoryId = salary.id, needsWantsTag = null),
        )
        val breakdown = reporting(txs).needsWantsBreakdown(ReportScope()).first()

        assertThat(breakdown.needsCents).isEqualTo(30_00L)
        assertThat(breakdown.wantsCents).isEqualTo(5_00L)
        // Incoming money (tx 5, salary) is never spending and must not be lumped into untagged.
        assertThat(breakdown.untaggedCents).isEqualTo(100_00L)
    }

    @Test
    fun `needs wants breakdown excludes incoming money even when explicitly tagged`() = runTest {
        val txs = listOf(
            tx(1, amountCents = -10_00, needsWantsTag = NeedsWants.NEEDS),
            // A refund or salary tagged NEEDS/WANTS by mistake (or a future automatic pass) must
            // still be excluded: spending is only ever about money going out.
            tx(2, amountCents = 500_00, needsWantsTag = NeedsWants.NEEDS),
            tx(3, amountCents = 200_00, needsWantsTag = NeedsWants.WANTS),
            tx(4, amountCents = 50_00, needsWantsTag = null),
        )
        val breakdown = reporting(txs).needsWantsBreakdown(ReportScope()).first()

        assertThat(breakdown.needsCents).isEqualTo(10_00L)
        assertThat(breakdown.wantsCents).isEqualTo(0L)
        assertThat(breakdown.untaggedCents).isEqualTo(0L)
    }

    @Test
    fun `same category can be tagged needs on one transaction and wants on another`() = runTest {
        val txs = listOf(
            tx(1, amountCents = -3_00, categoryId = rent.id, needsWantsTag = NeedsWants.NEEDS),
            tx(2, amountCents = -15_00, categoryId = rent.id, needsWantsTag = NeedsWants.WANTS),
        )
        val breakdown = reporting(txs).needsWantsBreakdown(ReportScope()).first()

        assertThat(breakdown.needsCents).isEqualTo(3_00L)
        assertThat(breakdown.wantsCents).isEqualTo(15_00L)
    }

    @Test
    fun `scope filters by account, global scope includes all accounts`() = runTest {
        val txs = listOf(
            tx(1, accountId = 1, amountCents = -10_00, categoryId = rent.id),
            tx(2, accountId = 2, amountCents = -20_00, categoryId = rent.id),
        )
        val r = reporting(txs)

        val account1Summary = r.periodSummary(ReportScope(accountIds = setOf(1))).first()
        assertThat(account1Summary.spendingCents).isEqualTo(10_00L)

        val globalSummary = r.periodSummary(ReportScope()).first()
        assertThat(globalSummary.spendingCents).isEqualTo(30_00L)
    }

    @Test
    fun `isTransfer transactions are excluded regardless of category`() = runTest {
        val txs = listOf(
            tx(1, amountCents = -50_00, categoryId = rent.id, isTransfer = true),
            tx(2, amountCents = -10_00, categoryId = rent.id),
        )
        val summary = reporting(txs).periodSummary(ReportScope()).first()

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

        val breakdown = reporting.categoryBreakdown(ReportScope()).first()

        assertThat(breakdown).hasSize(1)
        assertThat(breakdown.single().categoryId).isNull()
        assertThat(breakdown.single().categoryName).isEqualTo("Uncategorized")
        assertThat(breakdown.single().totalCents).isEqualTo(15_00L)
    }

    @Test
    fun `reporting flows re-emit when the underlying transactions change without a manual reload`() = runTest {
        val repository = FakeTransactionRepository(listOf(tx(1, amountCents = -10_00, categoryId = rent.id)))
        val reporting = DefaultReporting(repository, FakeCategoryRepository(listOf(rent)))

        assertThat(reporting.periodSummary(ReportScope()).first().spendingCents).isEqualTo(10_00L)

        repository.transactions.value = repository.transactions.value + tx(2, amountCents = -5_00, categoryId = rent.id)

        assertThat(reporting.periodSummary(ReportScope()).first().spendingCents).isEqualTo(15_00L)
    }
}
