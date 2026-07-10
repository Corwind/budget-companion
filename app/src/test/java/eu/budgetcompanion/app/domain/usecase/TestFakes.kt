package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.categorize.CategoryRuleEngine
import eu.budgetcompanion.app.domain.categorize.MerchantNormalizer
import eu.budgetcompanion.app.domain.classify.NeedsWantsClassifier
import eu.budgetcompanion.app.domain.classify.TransactionClassifier
import eu.budgetcompanion.app.domain.dedup.Deduplicator
import eu.budgetcompanion.app.domain.dedup.KeyedTransaction
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.ImportBatch
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.ParseResult
import eu.budgetcompanion.app.domain.model.ParsedTransaction
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.model.TransferDetectionResult
import eu.budgetcompanion.app.domain.parser.StatementParser
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.CategoryRuleRepository
import eu.budgetcompanion.app.domain.repository.ImportBatchRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import eu.budgetcompanion.app.domain.transfer.TransferDetector
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList

internal class FakeNormalizer : MerchantNormalizer {
    override fun normalize(rawDescription: String): String = rawDescription.trim().uppercase()
}

internal class FakeCategoryRuleEngine(
    private val matches: Map<String, Long> = emptyMap(),
) : CategoryRuleEngine {
    val calls = mutableListOf<Pair<String, String>>()
    val rulesSeen = mutableListOf<List<CategoryRule>>()

    override fun categorize(
        normalizedMerchant: String,
        rawDescription: String,
        rules: List<CategoryRule>,
    ): Long? {
        calls.add(normalizedMerchant to rawDescription)
        rulesSeen.add(rules)
        return matches[normalizedMerchant]
    }
}

internal class FakeCategoryRuleRepository(
    private val rules: List<CategoryRule> = emptyList(),
    private val existingMerchantRules: MutableMap<String, CategoryRule> = mutableMapOf(),
    private var nextId: Long = 100L,
    private val sortByPriorityDescending: Boolean = false,
    private val assignIdIgnoringExisting: Boolean = false,
) : CategoryRuleRepository {
    val upserted = mutableListOf<CategoryRule>()

    override suspend fun upsert(rule: CategoryRule): Long {
        val id = if (!assignIdIgnoringExisting && rule.id != 0L) rule.id else nextId++
        val stored = rule.copy(id = id)
        upserted.add(stored)
        existingMerchantRules[stored.pattern] = stored
        return id
    }

    override suspend fun getById(id: Long): CategoryRule? = upserted.firstOrNull { it.id == id }

    override suspend fun getAllOrderedByPriority(): List<CategoryRule> =
        if (upserted.isEmpty() && rules.isNotEmpty()) {
            rules
        } else if (sortByPriorityDescending) {
            upserted.sortedByDescending { it.priority }
        } else {
            upserted
        }

    override suspend fun findMerchantRule(pattern: String): CategoryRule? = existingMerchantRules[pattern]

    override suspend fun getAll(): List<CategoryRule> = if (upserted.isEmpty()) rules else upserted

    override suspend fun delete(id: Long) {
        upserted.removeAll { it.id == id }
    }
}

internal class FakeCategoryRepository(
    private var initialCount: Int = 0,
) : CategoryRepository {
    val upserted = mutableListOf<Category>()
    private var nextId = 1L

    override suspend fun upsert(category: Category): Long {
        val id = nextId++
        upserted.add(category.copy(id = id))
        return id
    }

    override suspend fun getById(id: Long): Category? = upserted.firstOrNull { it.id == id }

    override suspend fun getAll(): List<Category> = upserted

    override fun observeAll(): Flow<List<Category>> = flowOf(upserted)

    override suspend fun delete(id: Long) {
        upserted.removeAll { it.id == id }
    }

    override suspend fun count(): Int = initialCount + upserted.size
}

internal class FakeTransactionRepository(
    private val uncategorized: List<Transaction> = emptyList(),
    private val existingKeys: Set<String> = emptySet(),
    var nonTransfer: List<Transaction> = emptyList(),
    var categorized: List<Transaction> = emptyList(),
    var needsWantsTagged: List<Transaction> = emptyList(),
    /** Defaults to [uncategorized] so existing callers that only set that keep working unchanged. */
    private val autoCategorizable: List<Transaction>? = null,
) : TransactionRepository {
    val inserted = mutableListOf<Transaction>()
    val updates = mutableListOf<Triple<Long, Long?, String?>>()
    val linkedPairs = mutableListOf<Pair<Long, Long>>()
    val clearedCategoryIds = mutableListOf<Long>()
    val needsWantsTagUpdates = mutableListOf<Pair<Long, NeedsWants?>>()
    val needsWantsManualFlags = mutableListOf<Boolean>()

    override suspend fun insertAll(transactions: List<Transaction>): List<Long> {
        inserted.addAll(transactions)
        return transactions.indices.map { it.toLong() + 1 }
    }

    override suspend fun getByAccount(accountId: Long): List<Transaction> = emptyList()

    override suspend fun getById(id: Long): Transaction? =
        (inserted + nonTransfer + categorized + needsWantsTagged).firstOrNull { it.id == id }

    override fun observeByAccount(accountId: Long): Flow<List<Transaction>> = flowOf(emptyList())

    override suspend fun existingDedupKeys(accountId: Long): Set<String> = existingKeys

    override suspend fun getUncategorized(accountId: Long): List<Transaction> = uncategorized

    override suspend fun getAutoCategorizable(accountId: Long): List<Transaction> = autoCategorizable ?: uncategorized

    override suspend fun getAllCategorized(): List<Transaction> = categorized

    override suspend fun getAllNeedsWantsTagged(): List<Transaction> = needsWantsTagged

    override suspend fun updateCategorization(id: Long, categoryId: Long?, normalizedMerchant: String?) {
        updates.add(Triple(id, categoryId, normalizedMerchant))
    }

    override suspend fun getAllNonTransfer(): List<Transaction> = nonTransfer

    override fun observeAllNonTransfer(): Flow<List<Transaction>> = flowOf(nonTransfer)

    override suspend fun linkTransfer(idA: Long, idB: Long) {
        linkedPairs.add(idA to idB)
    }

    override suspend fun bulkSetCategory(ids: List<Long>, categoryId: Long?) {}

    override suspend fun setNeedsWantsTag(id: Long, tag: NeedsWants?, manuallySet: Boolean) {
        needsWantsTagUpdates.add(id to tag)
        needsWantsManualFlags.add(manuallySet)
    }

    override suspend fun clearCategory(categoryId: Long) {
        clearedCategoryIds.add(categoryId)
    }

    override suspend fun findSimilarTransactionIds(referenceIds: List<Long>): List<Long> = emptyList()
}

internal class FakeTransactionClassifier(
    private val predictions: Map<String, Long> = emptyMap(),
) : TransactionClassifier {
    val trainCalls = mutableListOf<List<Transaction>>()

    override suspend fun train(labeled: List<Transaction>) {
        trainCalls.add(labeled)
    }

    override fun predict(description: String, merchant: String?, amountCents: Long): Long? = predictions[description]
}

internal class FakeNeedsWantsClassifier(
    private val predictions: Map<String, NeedsWants> = emptyMap(),
) : NeedsWantsClassifier {
    val trainCalls = mutableListOf<List<Transaction>>()

    override suspend fun train(labeled: List<Transaction>) {
        trainCalls.add(labeled)
    }

    override fun predict(description: String, merchant: String?, amountCents: Long): NeedsWants? = predictions[description]
}

internal class FakeImportBatchRepository(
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

internal class FakeParser(private val result: ParseResult) : StatementParser {
    var lastBytes: ByteArray? = null
    var lastProfile: BankProfile? = null

    override fun parse(bytes: ByteArray, profile: BankProfile): ParseResult {
        lastBytes = bytes
        lastProfile = profile
        return result
    }
}

internal class FakeDeduplicator(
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

internal class FakeTransferDetector(
    var result: TransferDetectionResult,
) : TransferDetector {
    val calls = mutableListOf<Pair<List<Transaction>, Int>>()

    override fun detect(transactions: List<Transaction>, windowDays: Int): TransferDetectionResult {
        calls.add(transactions to windowDays)
        return result
    }
}

internal class FakeDetectTransfersUseCase(
    var result: TransferDetectionResult = TransferDetectionResult(emptyList(), emptyList()),
    private val callOrder: MutableList<String>? = null,
) : DetectTransfersUseCase {
    var calls: Int = 0

    override suspend fun detectAndAutoLink(): TransferDetectionResult {
        calls++
        callOrder?.add("detectTransfers")
        return result
    }
}

internal class FakeCategorizeTransactionsUseCase(
    var returnValue: Int = 0,
    private val callOrder: MutableList<String>? = null,
) : CategorizeTransactionsUseCase {
    val calls = mutableListOf<Long>()

    override suspend fun categorizeUncategorized(accountId: Long): Int {
        calls.add(accountId)
        callOrder?.add("categorize")
        return returnValue
    }
}

internal fun tx(id: Long, desc: String) = Transaction(
    id = id,
    accountId = 1L,
    date = LocalDate.of(2026, 1, 1),
    amountCents = -100,
    rawDescription = desc,
    dedupKey = "key$id",
)

internal fun tx(desc: String) = Transaction(
    id = 1L,
    accountId = 1L,
    date = LocalDate.of(2026, 1, 1),
    amountCents = -100,
    rawDescription = desc,
    dedupKey = "key",
)

internal fun parsedTx(day: Int, amount: Long, desc: String) =
    ParsedTransaction(LocalDate.of(2026, 1, day), amount, desc)

/** Collects every step emitted by an import progress [Flow], in order. */
internal suspend fun Flow<ImportProgress>.steps(): List<ImportProgress> = toList()

/**
 * Runs an import progress [Flow] to completion and returns its terminal [ImportResult]. Fails if
 * the flow never reaches [ImportProgress.Done] (e.g. it terminated in [ImportProgress.Failed]).
 */
internal suspend fun Flow<ImportProgress>.result(): ImportResult =
    (steps().last() as? ImportProgress.Done)?.result
        ?: error("Import flow did not complete with ImportProgress.Done")
