package eu.budgetcompanion.app.data.report

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.db.AppDatabase
import eu.budgetcompanion.app.data.repository.RoomAccountRepository
import eu.budgetcompanion.app.data.repository.RoomTransactionRepository
import eu.budgetcompanion.app.data.transfer.DefaultTransferDetector
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.report.ReportScope
import eu.budgetcompanion.app.domain.usecase.DefaultDetectTransfersUseCase
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private class NoCategoryRepository : CategoryRepository {
    override suspend fun upsert(category: Category): Long = 0
    override suspend fun getById(id: Long): Category? = null
    override suspend fun getAll(): List<Category> = emptyList()
    override fun observeAll(): Flow<List<Category>> = flowOf(emptyList())
    override suspend fun delete(id: Long) {}
    override suspend fun count(): Int = 0
}

@RunWith(RobolectricTestRunner::class)
class TransferReportingIntegrationTest {
    private lateinit var db: AppDatabase
    private lateinit var repository: RoomTransactionRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomTransactionRepository(db.transactionDao())
    }

    @After
    fun tearDown() { db.close() }

    @Test
    fun detectedAndAutoLinkedTransferIsExcludedFromReportTotals() = runTest {
        val accountRepo = RoomAccountRepository(db.accountDao())
        val checking = accountRepo.upsert(Account(name = "Checking", type = AccountType.CHECKING))
        val savings = accountRepo.upsert(Account(name = "Savings", type = AccountType.SAVINGS))

        repository.insertAll(
            listOf(
                Transaction(accountId = checking, date = LocalDate.of(2026, 1, 1), amountCents = -50_00, rawDescription = "out", dedupKey = "out"),
                Transaction(accountId = savings, date = LocalDate.of(2026, 1, 2), amountCents = 50_00, rawDescription = "in", dedupKey = "in"),
                Transaction(accountId = checking, date = LocalDate.of(2026, 1, 3), amountCents = -10_00, rawDescription = "groceries", dedupKey = "g"),
            ),
        )

        val useCase = DefaultDetectTransfersUseCase(DefaultTransferDetector(), repository)
        val result = useCase.detectAndAutoLink()
        assertThat(result.autoLink).hasSize(1)

        val reporting = DefaultReporting(repository, NoCategoryRepository())
        val summary = reporting.periodSummary(ReportScope()).first()

        assertThat(summary.spendingCents).isEqualTo(10_00L)
        assertThat(summary.incomeCents).isEqualTo(0L)
    }

    @Test
    fun reportingUpdatesLiveWhenATransferIsDetectedAfterTheFlowIsAlreadyCollecting() = runTest {
        val accountRepo = RoomAccountRepository(db.accountDao())
        val checking = accountRepo.upsert(Account(name = "Checking", type = AccountType.CHECKING))
        val savings = accountRepo.upsert(Account(name = "Savings", type = AccountType.SAVINGS))

        repository.insertAll(
            listOf(
                Transaction(accountId = checking, date = LocalDate.of(2026, 1, 1), amountCents = -50_00, rawDescription = "out", dedupKey = "out"),
                Transaction(accountId = savings, date = LocalDate.of(2026, 1, 2), amountCents = 50_00, rawDescription = "in", dedupKey = "in"),
            ),
        )

        val reporting = DefaultReporting(repository, NoCategoryRepository())
        val flow = reporting.periodSummary(ReportScope())

        val before = flow.first()
        assertThat(before.spendingCents).isEqualTo(50_00L)
        assertThat(before.incomeCents).isEqualTo(50_00L)

        DefaultDetectTransfersUseCase(DefaultTransferDetector(), repository).detectAndAutoLink()

        val after = flow.first()
        assertThat(after.spendingCents).isEqualTo(0L)
        assertThat(after.incomeCents).isEqualTo(0L)
    }

    @Test
    fun transferSplitAcrossTwoImportBatchesIsFullyExcludedAfterTheSecondDetectionPass() = runTest {
        val accountRepo = RoomAccountRepository(db.accountDao())
        val checking = accountRepo.upsert(Account(name = "Checking", type = AccountType.CHECKING))
        val savings = accountRepo.upsert(Account(name = "Savings", type = AccountType.SAVINGS))
        val useCase = DefaultDetectTransfersUseCase(DefaultTransferDetector(), repository)
        val reporting = DefaultReporting(repository, NoCategoryRepository())

        repository.insertAll(
            listOf(Transaction(accountId = checking, date = LocalDate.of(2026, 1, 1), amountCents = -50_00, rawDescription = "out", dedupKey = "out")),
        )
        useCase.detectAndAutoLink()
        assertThat(reporting.periodSummary(ReportScope()).first().spendingCents).isEqualTo(50_00L)

        repository.insertAll(
            listOf(Transaction(accountId = savings, date = LocalDate.of(2026, 1, 2), amountCents = 50_00, rawDescription = "in", dedupKey = "in")),
        )
        useCase.detectAndAutoLink()

        val summary = reporting.periodSummary(ReportScope()).first()
        assertThat(summary.spendingCents).isEqualTo(0L)
        assertThat(summary.incomeCents).isEqualTo(0L)
    }

    @Test
    fun linkedTransferIsExcludedFromMonthlyAnnualAndCategoryBreakdowns() = runTest {
        val accountRepo = RoomAccountRepository(db.accountDao())
        val checking = accountRepo.upsert(Account(name = "Checking", type = AccountType.CHECKING))
        val savings = accountRepo.upsert(Account(name = "Savings", type = AccountType.SAVINGS))

        repository.insertAll(
            listOf(
                Transaction(accountId = checking, date = LocalDate.of(2026, 3, 1), amountCents = -200_00, rawDescription = "out", dedupKey = "out"),
                Transaction(accountId = savings, date = LocalDate.of(2026, 3, 2), amountCents = 200_00, rawDescription = "in", dedupKey = "in"),
                Transaction(accountId = checking, date = LocalDate.of(2026, 3, 3), amountCents = -15_00, rawDescription = "groceries", dedupKey = "g"),
            ),
        )
        DefaultDetectTransfersUseCase(DefaultTransferDetector(), repository).detectAndAutoLink()

        val reporting = DefaultReporting(repository, NoCategoryRepository())
        val monthly = reporting.monthlySummaries(ReportScope()).first()
        val annual = reporting.annualSummaries(ReportScope()).first()
        val categories = reporting.categoryBreakdown(ReportScope()).first()

        assertThat(monthly).hasSize(1)
        assertThat(monthly.single().summary.spendingCents).isEqualTo(15_00L)
        assertThat(annual).hasSize(1)
        assertThat(annual.single().summary.spendingCents).isEqualTo(15_00L)
        assertThat(categories.sumOf { it.totalCents }).isEqualTo(15_00L)
    }

    @Test
    fun linkedTransferIsExcludedFromNeedsWantsBreakdown() = runTest {
        val accountRepo = RoomAccountRepository(db.accountDao())
        val checking = accountRepo.upsert(Account(name = "Checking", type = AccountType.CHECKING))
        val savings = accountRepo.upsert(Account(name = "Savings", type = AccountType.SAVINGS))

        repository.insertAll(
            listOf(
                Transaction(accountId = checking, date = LocalDate.of(2026, 3, 1), amountCents = -200_00, rawDescription = "out", dedupKey = "out"),
                Transaction(accountId = savings, date = LocalDate.of(2026, 3, 2), amountCents = 200_00, rawDescription = "in", dedupKey = "in"),
            ),
        )
        DefaultDetectTransfersUseCase(DefaultTransferDetector(), repository).detectAndAutoLink()

        val reporting = DefaultReporting(repository, NoCategoryRepository())
        val breakdown = reporting.needsWantsBreakdown(ReportScope()).first()

        assertThat(breakdown.needsCents).isEqualTo(0L)
        assertThat(breakdown.wantsCents).isEqualTo(0L)
        assertThat(breakdown.untaggedCents).isEqualTo(0L)
    }
}
