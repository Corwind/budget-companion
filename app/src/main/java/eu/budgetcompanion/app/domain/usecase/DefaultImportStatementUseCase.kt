package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.categorize.CategoryRuleEngine
import eu.budgetcompanion.app.domain.categorize.MerchantNormalizer
import eu.budgetcompanion.app.domain.dedup.Deduplicator
import eu.budgetcompanion.app.domain.model.ImportBatch
import eu.budgetcompanion.app.domain.model.ParseResult
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.parser.Camt053Parser
import eu.budgetcompanion.app.domain.parser.StatementParser
import eu.budgetcompanion.app.domain.repository.CategoryRuleRepository
import eu.budgetcompanion.app.domain.repository.ImportBatchRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository

class DefaultImportStatementUseCase(
    private val parser: StatementParser,
    private val deduplicator: Deduplicator,
    private val transactionRepository: TransactionRepository,
    private val importBatchRepository: ImportBatchRepository,
    private val normalizer: MerchantNormalizer,
    private val ruleEngine: CategoryRuleEngine,
    private val ruleRepository: CategoryRuleRepository,
    private val detectTransfers: DetectTransfersUseCase,
    private val now: () -> Long = System::currentTimeMillis,
    // Trailing default so existing (CSV-focused) positional constructions stay valid; production
    // wires the real parser by name via AppContainer.
    private val camtParser: Camt053Parser = Camt053Parser { ParseResult(emptyList()) },
) : ImportStatementUseCase {

    override suspend fun import(request: ImportRequest): ImportResult =
        runImport(
            accountId = request.accountId,
            fileName = request.fileName,
            bytes = request.bytes,
            bankProfileId = request.profile.id.takeIf { it != 0L },
        ) { parser.parse(request.bytes, request.profile) }

    override suspend fun importCamt053(accountId: Long, fileName: String, bytes: ByteArray): ImportResult =
        runImport(accountId, fileName, bytes, bankProfileId = null) { camtParser.parse(bytes) }

    /**
     * Shared import pipeline: whole-file dedup → [parse] → per-transaction dedup → persist batch +
     * categorized transactions → transfer detection. [parse] is invoked only after the checksum
     * check, so an already-imported file is skipped without parsing.
     */
    private suspend fun runImport(
        accountId: Long,
        fileName: String,
        bytes: ByteArray,
        bankProfileId: Long?,
        parse: () -> ParseResult,
    ): ImportResult {
        val checksum = deduplicator.fileChecksum(bytes)
        if (importBatchRepository.existsByChecksum(checksum)) {
            return ImportResult.AlreadyImported
        }

        val parseResult = parse()
        val existingKeys = transactionRepository.existingDedupKeys(accountId)
        val keyed = deduplicator.selectNew(accountId, parseResult.transactions, existingKeys)

        val batchId = importBatchRepository.insert(
            ImportBatch(
                accountId = accountId,
                fileName = fileName,
                importedAtEpochMs = now(),
                checksum = checksum,
                bankProfileId = bankProfileId,
                rowCount = parseResult.transactions.size,
            ),
        )

        val rules = ruleRepository.getAllOrderedByPriority()
        val transactions = keyed.map {
            val normalized = normalizer.normalize(it.transaction.rawDescription)
            val categoryId = ruleEngine.categorize(normalized, it.transaction.rawDescription, rules)
            Transaction(
                accountId = accountId,
                date = it.transaction.date,
                amountCents = it.transaction.amountCents,
                rawDescription = it.transaction.rawDescription,
                normalizedMerchant = normalized,
                categoryId = categoryId,
                dedupKey = it.dedupKey,
                sourceBatchId = batchId,
                bookedAt = it.transaction.bookedAt,
            )
        }
        transactionRepository.insertAll(transactions)

        detectTransfers.detectAndAutoLink()

        return ImportResult.Success(
            batchId = batchId,
            importedCount = keyed.size,
            duplicateCount = parseResult.transactions.size - keyed.size,
            parseErrors = parseResult.errors,
        )
    }
}
