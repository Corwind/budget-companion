package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.categorize.CategoryRuleEngine
import eu.budgetcompanion.app.domain.categorize.MerchantNormalizer
import eu.budgetcompanion.app.domain.dedup.Deduplicator
import eu.budgetcompanion.app.domain.model.ImportBatch
import eu.budgetcompanion.app.domain.model.Transaction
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
) : ImportStatementUseCase {

    override suspend fun import(request: ImportRequest): ImportResult {
        val checksum = deduplicator.fileChecksum(request.bytes)
        if (importBatchRepository.existsByChecksum(checksum)) {
            return ImportResult.AlreadyImported
        }

        val parseResult = parser.parse(request.bytes, request.profile)
        val existingKeys = transactionRepository.existingDedupKeys(request.accountId)
        val keyed = deduplicator.selectNew(request.accountId, parseResult.transactions, existingKeys)

        val batchId = importBatchRepository.insert(
            ImportBatch(
                accountId = request.accountId,
                fileName = request.fileName,
                importedAtEpochMs = now(),
                checksum = checksum,
                bankProfileId = request.profile.id.takeIf { it != 0L },
                rowCount = parseResult.transactions.size,
            ),
        )

        val rules = ruleRepository.getAllOrderedByPriority()
        val transactions = keyed.map {
            val normalized = normalizer.normalize(it.transaction.rawDescription)
            val categoryId = ruleEngine.categorize(normalized, it.transaction.rawDescription, rules)
            Transaction(
                accountId = request.accountId,
                date = it.transaction.date,
                amountCents = it.transaction.amountCents,
                rawDescription = it.transaction.rawDescription,
                normalizedMerchant = normalized,
                categoryId = categoryId,
                dedupKey = it.dedupKey,
                sourceBatchId = batchId,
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
