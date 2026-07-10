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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

class DefaultImportStatementUseCase(
    private val parser: StatementParser,
    private val deduplicator: Deduplicator,
    private val transactionRepository: TransactionRepository,
    private val importBatchRepository: ImportBatchRepository,
    private val normalizer: MerchantNormalizer,
    private val ruleEngine: CategoryRuleEngine,
    private val ruleRepository: CategoryRuleRepository,
    private val detectTransfers: DetectTransfersUseCase,
    private val categorizeTransactions: CategorizeTransactionsUseCase,
    private val now: () -> Long = System::currentTimeMillis,
    // Trailing default so existing (CSV-focused) positional constructions stay valid; production
    // wires the real parser by name via AppContainer.
    private val camtParser: Camt053Parser = Camt053Parser { ParseResult(emptyList()) },
) : ImportStatementUseCase {

    override fun import(request: ImportRequest): Flow<ImportProgress> =
        runImport(
            accountId = request.accountId,
            fileName = request.fileName,
            bytes = request.bytes,
            bankProfileId = request.profile.id.takeIf { it != 0L },
        ) { parser.parse(request.bytes, request.profile) }

    override fun importCamt053(accountId: Long, fileName: String, bytes: ByteArray): Flow<ImportProgress> =
        runImport(accountId, fileName, bytes, bankProfileId = null) { camtParser.parse(bytes) }

    /**
     * Shared import pipeline: whole-file dedup → [parse] → per-transaction dedup → persist batch +
     * rule-categorized transactions → classifier categorize/needs-wants → transfer detection.
     * [parse] is invoked only after the checksum check, so an already-imported file is skipped
     * without parsing. The classifier and transfer-detection steps only run when [keyed] is
     * non-empty, i.e. the file actually contributed at least one genuinely new row — there is
     * nothing to categorize or link if every row was a per-transaction duplicate.
     *
     * Emits an [ImportProgress] step before each stage so callers (e.g. the import UI) can show
     * live progress without blocking on the whole pipeline; terminates in exactly one
     * [ImportProgress.Done] or [ImportProgress.Failed]. The classifier and transfer-detector do
     * pure in-memory CPU work (training/prediction, pairwise comparison) with no dispatcher
     * guarantee of their own, so those two steps are explicitly run on [Dispatchers.Default] to
     * keep them off whatever dispatcher the flow is collected on.
     */
    private fun runImport(
        accountId: Long,
        fileName: String,
        bytes: ByteArray,
        bankProfileId: Long?,
        parse: () -> ParseResult,
    ): Flow<ImportProgress> = flow {
        emit(ImportProgress.CheckingDuplicate)
        val checksum = deduplicator.fileChecksum(bytes)
        if (importBatchRepository.existsByChecksum(checksum)) {
            emit(ImportProgress.Done(ImportResult.AlreadyImported))
            return@flow
        }

        emit(ImportProgress.Parsing)
        val parseResult = parse()

        emit(ImportProgress.Deduplicating)
        val existingKeys = transactionRepository.existingDedupKeys(accountId)
        val keyed = deduplicator.selectNew(accountId, parseResult.transactions, existingKeys)

        emit(ImportProgress.Persisting)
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

        if (keyed.isNotEmpty()) {
            // Only worth running the classifier/needs-wants pass and re-scanning for transfers when
            // this file actually contributed new rows — a file that's entirely per-row duplicates
            // (whole-file checksum unseen, but every row already imported) leaves nothing new to
            // categorize or match, so skip both to avoid pointless work.
            emit(ImportProgress.Categorizing)
            withContext(Dispatchers.Default) { categorizeTransactions.categorizeUncategorized(accountId) }

            emit(ImportProgress.DetectingTransfers)
            withContext(Dispatchers.Default) { detectTransfers.detectAndAutoLink() }
        }

        emit(
            ImportProgress.Done(
                ImportResult.Success(
                    batchId = batchId,
                    importedCount = keyed.size,
                    duplicateCount = parseResult.transactions.size - keyed.size,
                    parseErrors = parseResult.errors,
                ),
            ),
        )
    }.catch { e -> emit(ImportProgress.Failed(e.message ?: "Import failed")) }
}
