package eu.budgetcompanion.app.domain.usecase

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.db.AppDatabase
import eu.budgetcompanion.app.data.report.DefaultReporting
import eu.budgetcompanion.app.data.repository.RoomAccountRepository
import eu.budgetcompanion.app.data.repository.RoomTransactionRepository
import eu.budgetcompanion.app.data.transfer.DefaultTransferDetector
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.report.ReportScope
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

private class StubCategoryRepository : CategoryRepository {
    override suspend fun upsert(category: Category): Long = 0
    override suspend fun getById(id: Long): Category? = null
    override suspend fun getAll(): List<Category> = emptyList()
    override fun observeAll(): Flow<List<Category>> = flowOf(emptyList())
    override suspend fun delete(id: Long) {}
    override suspend fun count(): Int = 0
}

/**
 * Closes the loop for the "ambiguous transfer" user flow end to end: two same-day, same-amount
 * candidate transfers land in [eu.budgetcompanion.app.domain.model.TransferDetectionResult.ambiguous]
 * (because the detector legitimately refuses to guess which pairing is correct), the user confirms one
 * via [ConfirmTransferUseCase], and only the confirmed pair is then excluded from real
 * [DefaultReporting] totals -- proving a confirmed ambiguous transfer stops inflating income/spending.
 */
@RunWith(RobolectricTestRunner::class)
class AmbiguousTransferConfirmationPipelineTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() { db.close() }

    @Test
    fun confirmingAnAmbiguousCandidateExcludesItFromReportingTotals() = runTest {
        val accountRepo = RoomAccountRepository(db.accountDao())
        val checking = accountRepo.upsert(Account(name = "Checking", type = AccountType.CHECKING))
        val savings = accountRepo.upsert(Account(name = "Savings", type = AccountType.SAVINGS))

        val transactionRepository = RoomTransactionRepository(db.transactionDao())

        // Two same-day, same-amount outgoing legs from checking, and two matching incoming legs in
        // savings: every same-amount pairing is ambiguous (degree 2 on both sides), so the detector
        // must refuse to auto-link any of them.
        transactionRepository.insertAll(
            listOf(
                Transaction(
                    accountId = checking,
                    date = LocalDate.of(2026, 3, 1),
                    amountCents = -300_00,
                    rawDescription = "Transfer to savings A",
                    dedupKey = "out-a",
                ),
                Transaction(
                    accountId = checking,
                    date = LocalDate.of(2026, 3, 1),
                    amountCents = -300_00,
                    rawDescription = "Transfer to savings B",
                    dedupKey = "out-b",
                ),
                Transaction(
                    accountId = savings,
                    date = LocalDate.of(2026, 3, 1),
                    amountCents = 300_00,
                    rawDescription = "Transfer from checking A",
                    dedupKey = "in-a",
                ),
                Transaction(
                    accountId = savings,
                    date = LocalDate.of(2026, 3, 1),
                    amountCents = 300_00,
                    rawDescription = "Transfer from checking B",
                    dedupKey = "in-b",
                ),
                Transaction(
                    accountId = checking,
                    date = LocalDate.of(2026, 3, 2),
                    amountCents = -25_00,
                    rawDescription = "Groceries",
                    dedupKey = "groceries",
                ),
            ),
        )

        val detectTransfers = DefaultDetectTransfersUseCase(DefaultTransferDetector(), transactionRepository)
        val result = detectTransfers.detectAndAutoLink()

        assertThat(result.autoLink).isEmpty()
        assertThat(result.ambiguous).hasSize(4)

        // Before confirmation, both legs of every candidate still count as ordinary spending/income.
        val reportingBeforeConfirm = DefaultReporting(transactionRepository, StubCategoryRepository())
        val summaryBeforeConfirm = reportingBeforeConfirm.periodSummary(ReportScope()).first()
        assertThat(summaryBeforeConfirm.spendingCents).isEqualTo(625_00L)
        assertThat(summaryBeforeConfirm.incomeCents).isEqualTo(600_00L)

        // The user reviews the ambiguous candidates and confirms exactly one pairing.
        val confirmTransfer = DefaultConfirmTransferUseCase(transactionRepository)
        val confirmedCandidate = result.ambiguous.first()
        confirmTransfer.confirm(confirmedCandidate.outgoing.id, confirmedCandidate.incoming.id)

        val reporting = DefaultReporting(transactionRepository, StubCategoryRepository())
        val summary = reporting.periodSummary(ReportScope()).first()

        // The confirmed pair (300.00/300.00) is now excluded; the other unconfirmed pairing and the
        // unrelated groceries spend remain.
        assertThat(summary.spendingCents).isEqualTo(325_00L)
        assertThat(summary.incomeCents).isEqualTo(300_00L)
    }
}
