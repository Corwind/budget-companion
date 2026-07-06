package eu.budgetcompanion.app.domain.usecase

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.dedup.Deduplicator
import eu.budgetcompanion.app.domain.dedup.KeyedTransaction
import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.ImportBatch
import eu.budgetcompanion.app.domain.model.ParseError
import eu.budgetcompanion.app.domain.model.ParseResult
import eu.budgetcompanion.app.domain.model.ParsedTransaction
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.parser.StatementParser
import eu.budgetcompanion.app.domain.repository.ImportBatchRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Test

private class FakeParser(private val result: ParseResult) : StatementParser {
    var lastBytes: ByteArray? = null
    var lastProfile: BankProfile? = null

    override fun parse(bytes: ByteArray, profile: BankProfile): ParseResult {
        lastBytes = bytes
        lastProfile = profile
        return result
    }
}

private class FakeDeduplicator(
    private val checksum: String = "checksum",
) : Deduplicator {
    override fun fileChecksum(bytes: ByteArray): String = checksum

    override fun dedupKey(accountId: Long, transaction: ParsedTransaction): String =
        "$accountId|${transaction.date}|${transaction.amountCents}|${transaction.rawDescription}"

    override fun selectNew(
        accountId: Long,
        parsed: List<ParsedTransaction>,
        existingKeys: Set<String>,
    ): List<KeyedTransaction> =
        parsed
            .map { KeyedTransaction(it, dedupKey(accountId, it)) }
            .filterNot { it.dedupKey in existingKeys }
}

private class FakeTransactionRepository(
    private val existingKeys: Set<String> = emptySet(),
) : TransactionRepository {
    val inserted = mutableListOf<Transaction>()

    override suspend fun insertAll(transactions: List<Transaction>): List<Long> {
        inserted.addAll(transactions)
        return transactions.indices.map { it.toLong() + 1 }
    }

    override suspend fun getByAccount(accountId: Long): List<Transaction> = emptyList()

    override fun observeByAccount(accountId: Long): Flow<List<Transaction>> = flowOf(emptyList())

    override suspend fun existingDedupKeys(accountId: Long): Set<String> = existingKeys
}

private class FakeImportBatchRepository(
    private val existingChecksum: String? = null,
    private val assignedId: Long = 42L,
) : ImportBatchRepository {
    val inserted = mutableListOf<ImportBatch>()

    override suspend fun insert(batch: ImportBatch): Long {
        inserted.add(batch)
        return assignedId
    }

    override suspend fun existsByChecksum(checksum: String): Boolean = checksum == existingChecksum

    override suspend fun getById(id: Long): ImportBatch? = inserted.firstOrNull { it.id == id }
}

private val PROFILE = BankProfile(
    id = 7L,
    bankName = "Bank",
    delimiter = ',',
    decimalSeparator = '.',
    dateFormat = "yyyy-MM-dd",
    amountMode = AmountMode.SINGLE_SIGNED,
    dateColumn = 0,
    descriptionColumn = 1,
    amountColumn = 2,
)

private fun tx(day: Int, amount: Long, desc: String) =
    ParsedTransaction(LocalDate.of(2026, 1, day), amount, desc)

private fun request(
    accountId: Long = 1L,
    fileName: String = "statement.csv",
    bytes: ByteArray = byteArrayOf(1, 2, 3),
    profile: BankProfile = PROFILE,
) = ImportRequest(accountId, fileName, bytes, profile)

class DefaultImportStatementUseCaseTest {

    @Test
    fun happyPath_persistsBatchAndTransactionsWithCounts() = runTest {
        val parsed = listOf(tx(1, -100, "a"), tx(2, 250, "b"))
        val parser = FakeParser(ParseResult(parsed))
        val txRepo = FakeTransactionRepository()
        val batchRepo = FakeImportBatchRepository(assignedId = 99L)
        val useCase = DefaultImportStatementUseCase(
            parser, FakeDeduplicator(), txRepo, batchRepo, now = { 1000L },
        )

        val result = useCase.import(request(accountId = 5L)) as ImportResult.Success

        assertThat(result.batchId).isEqualTo(99L)
        assertThat(result.importedCount).isEqualTo(2)
        assertThat(result.duplicateCount).isEqualTo(0)
        assertThat(result.parseErrors).isEmpty()

        assertThat(batchRepo.inserted).hasSize(1)
        val batch = batchRepo.inserted.single()
        assertThat(batch.accountId).isEqualTo(5L)
        assertThat(batch.fileName).isEqualTo("statement.csv")
        assertThat(batch.rowCount).isEqualTo(2)
        assertThat(batch.checksum).isEqualTo("checksum")

        assertThat(txRepo.inserted).hasSize(2)
        txRepo.inserted.forEach {
            assertThat(it.accountId).isEqualTo(5L)
            assertThat(it.sourceBatchId).isEqualTo(99L)
        }
        assertThat(txRepo.inserted.map { it.dedupKey }).containsNoDuplicates()
        assertThat(txRepo.inserted[0].date).isEqualTo(LocalDate.of(2026, 1, 1))
        assertThat(txRepo.inserted[0].amountCents).isEqualTo(-100)
        assertThat(txRepo.inserted[0].rawDescription).isEqualTo("a")
    }

    @Test
    fun alreadyImported_whenChecksumExists_insertsNothing() = runTest {
        val parser = FakeParser(ParseResult(listOf(tx(1, -100, "a"))))
        val txRepo = FakeTransactionRepository()
        val batchRepo = FakeImportBatchRepository(existingChecksum = "checksum")
        val useCase = DefaultImportStatementUseCase(
            parser, FakeDeduplicator("checksum"), txRepo, batchRepo,
        )

        val result = useCase.import(request())

        assertThat(result).isEqualTo(ImportResult.AlreadyImported)
        assertThat(batchRepo.inserted).isEmpty()
        assertThat(txRepo.inserted).isEmpty()
        assertThat(parser.lastBytes).isNull()
    }

    @Test
    fun duplicates_skippedViaExistingKeys_countedCorrectly() = runTest {
        val dup = tx(1, -100, "a")
        val fresh = tx(2, 250, "b")
        val parser = FakeParser(ParseResult(listOf(dup, fresh)))
        val dedup = FakeDeduplicator()
        val existing = setOf(dedup.dedupKey(3L, dup))
        val txRepo = FakeTransactionRepository(existingKeys = existing)
        val batchRepo = FakeImportBatchRepository()
        val useCase = DefaultImportStatementUseCase(parser, dedup, txRepo, batchRepo)

        val result = useCase.import(request(accountId = 3L)) as ImportResult.Success

        assertThat(result.importedCount).isEqualTo(1)
        assertThat(result.duplicateCount).isEqualTo(1)
        assertThat(txRepo.inserted).hasSize(1)
        assertThat(txRepo.inserted.single().rawDescription).isEqualTo("b")
        assertThat(batchRepo.inserted.single().rowCount).isEqualTo(2)
    }

    @Test
    fun parseErrors_propagatedIntoSuccess() = runTest {
        val errors = listOf(
            ParseError(3, "bad amount", "x;y;z"),
            ParseError(5, "bad date", "p;q;r"),
        )
        val parser = FakeParser(ParseResult(listOf(tx(1, -100, "a")), errors))
        val useCase = DefaultImportStatementUseCase(
            parser, FakeDeduplicator(), FakeTransactionRepository(), FakeImportBatchRepository(),
        )

        val result = useCase.import(request()) as ImportResult.Success

        assertThat(result.parseErrors).isEqualTo(errors)
        assertThat(result.importedCount).isEqualTo(1)
    }

    @Test
    fun injectedClock_usedForImportedAt() = runTest {
        val batchRepo = FakeImportBatchRepository()
        val useCase = DefaultImportStatementUseCase(
            FakeParser(ParseResult(emptyList())),
            FakeDeduplicator(),
            FakeTransactionRepository(),
            batchRepo,
            now = { 123456789L },
        )

        useCase.import(request())

        assertThat(batchRepo.inserted.single().importedAtEpochMs).isEqualTo(123456789L)
    }

    @Test
    fun bankProfileId_nullWhenProfileIdZero() = runTest {
        val batchRepo = FakeImportBatchRepository()
        val useCase = DefaultImportStatementUseCase(
            FakeParser(ParseResult(emptyList())),
            FakeDeduplicator(),
            FakeTransactionRepository(),
            batchRepo,
        )

        useCase.import(request(profile = PROFILE.copy(id = 0L)))

        assertThat(batchRepo.inserted.single().bankProfileId).isNull()
    }

    @Test
    fun bankProfileId_setWhenProfileIdNonZero() = runTest {
        val batchRepo = FakeImportBatchRepository()
        val useCase = DefaultImportStatementUseCase(
            FakeParser(ParseResult(emptyList())),
            FakeDeduplicator(),
            FakeTransactionRepository(),
            batchRepo,
        )

        useCase.import(request(profile = PROFILE.copy(id = 7L)))

        assertThat(batchRepo.inserted.single().bankProfileId).isEqualTo(7L)
    }

    @Test
    fun emptyParse_successWithZeroCounts() = runTest {
        val txRepo = FakeTransactionRepository()
        val batchRepo = FakeImportBatchRepository()
        val useCase = DefaultImportStatementUseCase(
            FakeParser(ParseResult(emptyList())), FakeDeduplicator(), txRepo, batchRepo,
        )

        val result = useCase.import(request()) as ImportResult.Success

        assertThat(result.importedCount).isEqualTo(0)
        assertThat(result.duplicateCount).isEqualTo(0)
        assertThat(result.parseErrors).isEmpty()
        assertThat(txRepo.inserted).isEmpty()
        assertThat(batchRepo.inserted.single().rowCount).isEqualTo(0)
    }
}
