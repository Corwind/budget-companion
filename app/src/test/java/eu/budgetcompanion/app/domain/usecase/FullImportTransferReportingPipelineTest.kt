package eu.budgetcompanion.app.domain.usecase

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.categorize.DefaultCategoryRuleEngine
import eu.budgetcompanion.app.data.categorize.DefaultMerchantNormalizer
import eu.budgetcompanion.app.data.db.AppDatabase
import eu.budgetcompanion.app.data.dedup.DefaultDeduplicator
import eu.budgetcompanion.app.data.repository.RoomAccountRepository
import eu.budgetcompanion.app.data.repository.RoomCategoryRuleRepository
import eu.budgetcompanion.app.data.repository.RoomImportBatchRepository
import eu.budgetcompanion.app.data.repository.RoomTransactionRepository
import eu.budgetcompanion.app.data.report.DefaultReporting
import eu.budgetcompanion.app.data.transfer.DefaultTransferDetector
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.ParseResult
import eu.budgetcompanion.app.domain.model.ParsedTransaction
import eu.budgetcompanion.app.domain.parser.StatementParser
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

private class NoCategoryRepository : CategoryRepository {
    override suspend fun upsert(category: Category): Long = 0
    override suspend fun getById(id: Long): Category? = null
    override suspend fun getAll(): List<Category> = emptyList()
    override fun observeAll(): Flow<List<Category>> = flowOf(emptyList())
    override suspend fun delete(id: Long) {}
    override suspend fun count(): Int = 0
}

/** Parser stub that returns whatever [ParseResult] was configured — the CSV/CAMT grammar is irrelevant here. */
private class StubParser(private val result: ParseResult) : StatementParser {
    override fun parse(bytes: ByteArray, profile: BankProfile): ParseResult = result
}

/** No-op stand-in — this test exercises transfer detection/reporting, not classifier categorization. */
private class NoOpCategorizeTransactionsUseCase : CategorizeTransactionsUseCase {
    override suspend fun categorizeUncategorized(accountId: Long): Int = 0
}

/**
 * Exercises the real Phase 9 "import auto-detection" pipeline end-to-end — two separate real
 * [DefaultImportStatementUseCase.import] calls (as if the user imported a checking export, then a
 * savings export, on two separate occasions) through real dedup/categorization/repositories/Room —
 * to confirm the transfer that spans both files is fully excluded from real [DefaultReporting] totals.
 */
@RunWith(RobolectricTestRunner::class)
class FullImportTransferReportingPipelineTest {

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
    fun transferImportedAsTwoSeparateStatementFilesIsExcludedFromRealReportingTotals() = runTest {
        val accountRepo = RoomAccountRepository(db.accountDao())
        val checking = accountRepo.upsert(Account(name = "Checking", type = AccountType.CHECKING))
        val savings = accountRepo.upsert(Account(name = "Savings", type = AccountType.SAVINGS))

        val transactionRepository = RoomTransactionRepository(db.transactionDao())
        val importBatchRepository = RoomImportBatchRepository(db.importBatchDao())
        val ruleRepository = RoomCategoryRuleRepository(db.categoryRuleDao())
        val detectTransfers = DefaultDetectTransfersUseCase(DefaultTransferDetector(), transactionRepository)
        val profile = BankProfile(
            bankName = "Test Bank",
            delimiter = ',',
            decimalSeparator = '.',
            dateFormat = "yyyy-MM-dd",
            amountMode = AmountMode.SINGLE_SIGNED,
            dateColumn = 0,
            descriptionColumn = 1,
            amountColumn = 2,
        )

        val checkingImport = DefaultImportStatementUseCase(
            parser = StubParser(
                ParseResult(
                    listOf(
                        ParsedTransaction(date = LocalDate.of(2026, 2, 1), amountCents = -300_00, rawDescription = "Transfer to savings"),
                        ParsedTransaction(date = LocalDate.of(2026, 2, 2), amountCents = -25_00, rawDescription = "Groceries"),
                    ),
                ),
            ),
            deduplicator = DefaultDeduplicator(),
            transactionRepository = transactionRepository,
            importBatchRepository = importBatchRepository,
            normalizer = DefaultMerchantNormalizer(),
            ruleEngine = DefaultCategoryRuleEngine(),
            ruleRepository = ruleRepository,
            detectTransfers = detectTransfers,
            categorizeTransactions = NoOpCategorizeTransactionsUseCase(),
        )
        checkingImport.import(ImportRequest(accountId = checking, fileName = "checking.csv", bytes = "checking-export".toByteArray(), profile = profile)).result()

        // Nothing to pair with yet: the checking leg alone still counts as spending.
        val reportingAfterFirstImport = DefaultReporting(transactionRepository, NoCategoryRepository())
        assertThat(reportingAfterFirstImport.periodSummary(ReportScope()).first().spendingCents).isEqualTo(325_00L)

        val savingsImport = DefaultImportStatementUseCase(
            parser = StubParser(
                ParseResult(
                    listOf(
                        ParsedTransaction(date = LocalDate.of(2026, 2, 2), amountCents = 300_00, rawDescription = "Transfer from checking"),
                    ),
                ),
            ),
            deduplicator = DefaultDeduplicator(),
            transactionRepository = transactionRepository,
            importBatchRepository = importBatchRepository,
            normalizer = DefaultMerchantNormalizer(),
            ruleEngine = DefaultCategoryRuleEngine(),
            ruleRepository = ruleRepository,
            detectTransfers = detectTransfers,
            categorizeTransactions = NoOpCategorizeTransactionsUseCase(),
        )
        savingsImport.import(ImportRequest(accountId = savings, fileName = "savings.csv", bytes = "savings-export".toByteArray(), profile = profile)).result()

        val reporting = DefaultReporting(transactionRepository, NoCategoryRepository())
        val summary = reporting.periodSummary(ReportScope()).first()

        // Only the unrelated groceries spend should remain; the 300.00 transfer must not appear as
        // both 300.00 of checking spending and 300.00 of savings income.
        assertThat(summary.spendingCents).isEqualTo(25_00L)
        assertThat(summary.incomeCents).isEqualTo(0L)
    }
}
