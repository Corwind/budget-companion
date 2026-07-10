package eu.budgetcompanion.app.domain.usecase

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.MatcherType
import eu.budgetcompanion.app.domain.model.ParseError
import eu.budgetcompanion.app.domain.model.ParseResult
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Test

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

private fun request(
    accountId: Long = 1L,
    fileName: String = "statement.csv",
    bytes: ByteArray = byteArrayOf(1, 2, 3),
    profile: BankProfile = PROFILE,
) = ImportRequest(accountId, fileName, bytes, profile)

class DefaultImportStatementUseCaseTest {

    @Test
    fun freshImportWithNewRows_emitsAllStepsInOrderEndingInDone() = runTest {
        val parsed = listOf(parsedTx(1, -100, "a"), parsedTx(2, 250, "b"))
        val parser = FakeParser(ParseResult(parsed))
        val useCase = DefaultImportStatementUseCase(
            parser, FakeDeduplicator(), FakeTransactionRepository(), FakeImportBatchRepository(),
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(), FakeDetectTransfersUseCase(), FakeCategorizeTransactionsUseCase(),
        )

        val steps = useCase.import(request()).steps()

        assertThat(steps.dropLast(1)).containsExactly(
            ImportProgress.CheckingDuplicate,
            ImportProgress.Parsing,
            ImportProgress.Deduplicating,
            ImportProgress.Persisting,
            ImportProgress.Categorizing,
            ImportProgress.DetectingTransfers,
        ).inOrder()
        val last = steps.last()
        assertThat(last).isInstanceOf(ImportProgress.Done::class.java)
        assertThat((last as ImportProgress.Done).result).isInstanceOf(ImportResult.Success::class.java)
    }

    @Test
    fun alreadyImportedWholeFile_shortCircuitsAfterCheckingDuplicate() = runTest {
        val parser = FakeParser(ParseResult(listOf(parsedTx(1, -100, "a"))))
        val batchRepo = FakeImportBatchRepository(existingChecksum = "checksum")
        val useCase = DefaultImportStatementUseCase(
            parser, FakeDeduplicator("checksum"), FakeTransactionRepository(), batchRepo,
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(), FakeDetectTransfersUseCase(), FakeCategorizeTransactionsUseCase(),
        )

        val steps = useCase.import(request()).steps()

        assertThat(steps).containsExactly(
            ImportProgress.CheckingDuplicate,
            ImportProgress.Done(ImportResult.AlreadyImported),
        ).inOrder()
    }

    @Test
    fun fileOfOnlyPerTransactionDuplicates_skipsCategorizingAndDetectingTransfersSteps() = runTest {
        val dup = parsedTx(1, -100, "a")
        val parser = FakeParser(ParseResult(listOf(dup)))
        val dedup = FakeDeduplicator()
        val existing = setOf(dedup.dedupKey(3L, dup))
        val txRepo = FakeTransactionRepository(existingKeys = existing)
        val useCase = DefaultImportStatementUseCase(
            parser, dedup, txRepo, FakeImportBatchRepository(), FakeNormalizer(), FakeCategoryRuleEngine(),
            FakeCategoryRuleRepository(), FakeDetectTransfersUseCase(), FakeCategorizeTransactionsUseCase(),
        )

        val steps = useCase.import(request(accountId = 3L)).steps()

        assertThat(steps.dropLast(1)).containsExactly(
            ImportProgress.CheckingDuplicate,
            ImportProgress.Parsing,
            ImportProgress.Deduplicating,
            ImportProgress.Persisting,
        ).inOrder()
        assertThat(steps.last()).isInstanceOf(ImportProgress.Done::class.java)
    }

    @Test
    fun checksumFailure_emitsFailedInsteadOfDone() = runTest {
        val parser = FakeParser(ParseResult(emptyList()))
        val failingDeduplicator = object : eu.budgetcompanion.app.domain.dedup.Deduplicator by FakeDeduplicator() {
            override fun fileChecksum(bytes: ByteArray): String = error("checksum boom")
        }
        val useCase = DefaultImportStatementUseCase(
            parser, failingDeduplicator, FakeTransactionRepository(), FakeImportBatchRepository(),
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(), FakeDetectTransfersUseCase(), FakeCategorizeTransactionsUseCase(),
        )

        val steps = useCase.import(request()).steps()

        assertThat(steps).hasSize(2)
        assertThat(steps.first()).isEqualTo(ImportProgress.CheckingDuplicate)
        val last = steps.last()
        assertThat(last).isInstanceOf(ImportProgress.Failed::class.java)
        assertThat((last as ImportProgress.Failed).message).isEqualTo("checksum boom")
    }

    @Test
    fun happyPath_persistsBatchAndTransactionsWithCounts() = runTest {
        val parsed = listOf(parsedTx(1, -100, "a"), parsedTx(2, 250, "b"))
        val parser = FakeParser(ParseResult(parsed))
        val txRepo = FakeTransactionRepository()
        val batchRepo = FakeImportBatchRepository(assignedId = 99L)
        val useCase = DefaultImportStatementUseCase(
            parser, FakeDeduplicator(), txRepo, batchRepo,
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(), FakeDetectTransfersUseCase(), FakeCategorizeTransactionsUseCase(),
            now = { 1000L },
        )

        val result = useCase.import(request(accountId = 5L)).result() as ImportResult.Success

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
    fun successfulImport_invokesTransferDetectionExactlyOnce() = runTest {
        val parsed = listOf(parsedTx(1, -100, "a"), parsedTx(2, 250, "b"))
        val parser = FakeParser(ParseResult(parsed))
        val detectTransfers = FakeDetectTransfersUseCase()
        val useCase = DefaultImportStatementUseCase(
            parser, FakeDeduplicator(), FakeTransactionRepository(), FakeImportBatchRepository(),
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(), detectTransfers, FakeCategorizeTransactionsUseCase(),
        )

        useCase.import(request()).result()

        assertThat(detectTransfers.calls).isEqualTo(1)
    }

    @Test
    fun alreadyImported_whenChecksumExists_insertsNothing() = runTest {
        val parser = FakeParser(ParseResult(listOf(parsedTx(1, -100, "a"))))
        val txRepo = FakeTransactionRepository()
        val batchRepo = FakeImportBatchRepository(existingChecksum = "checksum")
        val detectTransfers = FakeDetectTransfersUseCase()
        val categorize = FakeCategorizeTransactionsUseCase()
        val useCase = DefaultImportStatementUseCase(
            parser, FakeDeduplicator("checksum"), txRepo, batchRepo,
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(), detectTransfers, categorize,
        )

        val result = useCase.import(request()).result()

        assertThat(result).isEqualTo(ImportResult.AlreadyImported)
        assertThat(batchRepo.inserted).isEmpty()
        assertThat(txRepo.inserted).isEmpty()
        assertThat(parser.lastBytes).isNull()
        assertThat(detectTransfers.calls).isEqualTo(0)
        assertThat(categorize.calls).isEmpty()
    }

    @Test
    fun newTransactions_triggerCategorizeThenTransferDetection_inOrder() = runTest {
        val callOrder = mutableListOf<String>()
        val parsed = listOf(parsedTx(1, -100, "a"), parsedTx(2, 250, "b"))
        val parser = FakeParser(ParseResult(parsed))
        val categorize = FakeCategorizeTransactionsUseCase(callOrder = callOrder)
        val detectTransfers = FakeDetectTransfersUseCase(callOrder = callOrder)
        val useCase = DefaultImportStatementUseCase(
            parser, FakeDeduplicator(), FakeTransactionRepository(), FakeImportBatchRepository(),
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(), detectTransfers, categorize,
        )

        useCase.import(request(accountId = 5L)).result()

        assertThat(categorize.calls).containsExactly(5L)
        assertThat(detectTransfers.calls).isEqualTo(1)
        assertThat(callOrder).containsExactly("categorize", "detectTransfers").inOrder()
    }

    @Test
    fun fileWithOnlyPerTransactionDuplicates_skipsCategorizeAndTransferDetection() = runTest {
        val dup = parsedTx(1, -100, "a")
        val parser = FakeParser(ParseResult(listOf(dup)))
        val dedup = FakeDeduplicator()
        val existing = setOf(dedup.dedupKey(3L, dup))
        val txRepo = FakeTransactionRepository(existingKeys = existing)
        val categorize = FakeCategorizeTransactionsUseCase()
        val detectTransfers = FakeDetectTransfersUseCase()
        val useCase = DefaultImportStatementUseCase(
            parser, dedup, txRepo, FakeImportBatchRepository(), FakeNormalizer(), FakeCategoryRuleEngine(),
            FakeCategoryRuleRepository(), detectTransfers, categorize,
        )

        val result = useCase.import(request(accountId = 3L)).result() as ImportResult.Success

        assertThat(result.importedCount).isEqualTo(0)
        assertThat(txRepo.inserted).isEmpty()
        assertThat(categorize.calls).isEmpty()
        assertThat(detectTransfers.calls).isEqualTo(0)
    }

    @Test
    fun duplicates_skippedViaExistingKeys_countedCorrectly() = runTest {
        val dup = parsedTx(1, -100, "a")
        val fresh = parsedTx(2, 250, "b")
        val parser = FakeParser(ParseResult(listOf(dup, fresh)))
        val dedup = FakeDeduplicator()
        val existing = setOf(dedup.dedupKey(3L, dup))
        val txRepo = FakeTransactionRepository(existingKeys = existing)
        val batchRepo = FakeImportBatchRepository()
        val useCase = DefaultImportStatementUseCase(
            parser, dedup, txRepo, batchRepo, FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(),
            FakeDetectTransfersUseCase(), FakeCategorizeTransactionsUseCase(),
        )

        val result = useCase.import(request(accountId = 3L)).result() as ImportResult.Success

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
        val parser = FakeParser(ParseResult(listOf(parsedTx(1, -100, "a")), errors))
        val useCase = DefaultImportStatementUseCase(
            parser, FakeDeduplicator(), FakeTransactionRepository(), FakeImportBatchRepository(),
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(), FakeDetectTransfersUseCase(),
            FakeCategorizeTransactionsUseCase(),
        )

        val result = useCase.import(request()).result() as ImportResult.Success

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
            FakeNormalizer(),
            FakeCategoryRuleEngine(),
            FakeCategoryRuleRepository(),
            FakeDetectTransfersUseCase(),
            FakeCategorizeTransactionsUseCase(),
            now = { 123456789L },
        )

        useCase.import(request()).result()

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
            FakeNormalizer(),
            FakeCategoryRuleEngine(),
            FakeCategoryRuleRepository(),
            FakeDetectTransfersUseCase(),
            FakeCategorizeTransactionsUseCase(),
        )

        useCase.import(request(profile = PROFILE.copy(id = 0L))).result()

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
            FakeNormalizer(),
            FakeCategoryRuleEngine(),
            FakeCategoryRuleRepository(),
            FakeDetectTransfersUseCase(),
            FakeCategorizeTransactionsUseCase(),
        )

        useCase.import(request(profile = PROFILE.copy(id = 7L))).result()

        assertThat(batchRepo.inserted.single().bankProfileId).isEqualTo(7L)
    }

    @Test
    fun emptyParse_successWithZeroCounts() = runTest {
        val txRepo = FakeTransactionRepository()
        val batchRepo = FakeImportBatchRepository()
        val useCase = DefaultImportStatementUseCase(
            FakeParser(ParseResult(emptyList())), FakeDeduplicator(), txRepo, batchRepo,
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(), FakeDetectTransfersUseCase(), FakeCategorizeTransactionsUseCase(),
        )

        val result = useCase.import(request()).result() as ImportResult.Success

        assertThat(result.importedCount).isEqualTo(0)
        assertThat(result.duplicateCount).isEqualTo(0)
        assertThat(result.parseErrors).isEmpty()
        assertThat(txRepo.inserted).isEmpty()
        assertThat(batchRepo.inserted.single().rowCount).isEqualTo(0)
    }

    @Test
    fun matchedTransactions_getCategoryIdAndNormalizedMerchant() = runTest {
        val parsed = listOf(parsedTx(1, -500, "coffee shop"), parsedTx(2, -200, "unknown vendor"))
        val parser = FakeParser(ParseResult(parsed))
        val txRepo = FakeTransactionRepository()
        val batchRepo = FakeImportBatchRepository()
        val normalizer = FakeNormalizer()
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.KEYWORD, pattern = "COFFEE", categoryId = 9L, priority = 1),
        )
        val ruleEngine = FakeCategoryRuleEngine(matches = mapOf("COFFEE SHOP" to 9L))
        val ruleRepo = FakeCategoryRuleRepository(rules)
        val useCase = DefaultImportStatementUseCase(
            parser, FakeDeduplicator(), txRepo, batchRepo, normalizer, ruleEngine, ruleRepo, FakeDetectTransfersUseCase(), FakeCategorizeTransactionsUseCase(),
        )

        useCase.import(request()).result()

        val matched = txRepo.inserted.first { it.rawDescription == "coffee shop" }
        assertThat(matched.categoryId).isEqualTo(9L)
        assertThat(matched.normalizedMerchant).isEqualTo("COFFEE SHOP")

        val unmatched = txRepo.inserted.first { it.rawDescription == "unknown vendor" }
        assertThat(unmatched.categoryId).isNull()
        assertThat(unmatched.normalizedMerchant).isEqualTo("UNKNOWN VENDOR")

        assertThat(ruleEngine.rulesSeen).isNotEmpty()
        ruleEngine.rulesSeen.forEach { assertThat(it).isEqualTo(rules) }
    }

    @Test
    fun unmatchedTransactions_persistWithNullCategoryButNormalizedMerchantSet() = runTest {
        val parsed = listOf(parsedTx(1, -500, "random store"))
        val parser = FakeParser(ParseResult(parsed))
        val txRepo = FakeTransactionRepository()
        val batchRepo = FakeImportBatchRepository()
        val useCase = DefaultImportStatementUseCase(
            parser, FakeDeduplicator(), txRepo, batchRepo,
            FakeNormalizer(), FakeCategoryRuleEngine(), FakeCategoryRuleRepository(), FakeDetectTransfersUseCase(), FakeCategorizeTransactionsUseCase(),
        )

        useCase.import(request()).result()

        val inserted = txRepo.inserted.single()
        assertThat(inserted.categoryId).isNull()
        assertThat(inserted.normalizedMerchant).isEqualTo("RANDOM STORE")
    }

    @Test
    fun rules_fetchedOnceFromRepository() = runTest {
        val parsed = listOf(parsedTx(1, -100, "a"), parsedTx(2, -200, "b"))
        val parser = FakeParser(ParseResult(parsed))
        val ruleEngine = FakeCategoryRuleEngine()
        val rules = listOf(
            CategoryRule(id = 1, matcherType = MatcherType.KEYWORD, pattern = "X", categoryId = 1L, priority = 1),
        )
        val useCase = DefaultImportStatementUseCase(
            parser, FakeDeduplicator(), FakeTransactionRepository(), FakeImportBatchRepository(),
            FakeNormalizer(), ruleEngine, FakeCategoryRuleRepository(rules), FakeDetectTransfersUseCase(), FakeCategorizeTransactionsUseCase(),
        )

        useCase.import(request()).result()

        assertThat(ruleEngine.rulesSeen).hasSize(2)
        ruleEngine.rulesSeen.forEach { assertThat(it).isEqualTo(rules) }
    }
}
