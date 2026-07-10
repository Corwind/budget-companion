package eu.budgetcompanion.app.domain.repository

import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.ImportBatch
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.model.WidgetConfig
import kotlinx.coroutines.flow.Flow

interface AccountRepository {
    suspend fun upsert(account: Account): Long
    suspend fun getById(id: Long): Account?
    suspend fun getAll(): List<Account>
    fun observeAll(): Flow<List<Account>>
}

interface TransactionRepository {
    suspend fun insertAll(transactions: List<Transaction>): List<Long>
    suspend fun getByAccount(accountId: Long): List<Transaction>
    /** A single transaction by id, regardless of account or current filters — e.g. to resolve a transfer's paired transaction. */
    suspend fun getById(id: Long): Transaction?
    fun observeByAccount(accountId: Long): Flow<List<Transaction>>
    /** All dedup keys already stored for an account, for per-transaction dedup. */
    suspend fun existingDedupKeys(accountId: Long): Set<String>
    /** Transactions in an account that have no category yet, for on-demand categorization. */
    suspend fun getUncategorized(accountId: Long): List<Transaction>
    /**
     * Every transaction in an account whose category is not user-set
     * ([Transaction.categoryManuallySet] == false) — both never-categorized transactions and ones
     * a rule/classifier previously auto-assigned. Used by "categorize now" so a later, better-
     * trained pass can improve on an earlier automatic guess, while never touching anything the
     * user categorized by hand.
     */
    suspend fun getAutoCategorizable(accountId: Long): List<Transaction>
    /** Every already-categorized transaction, across all accounts — training data for the classifier. */
    suspend fun getAllCategorized(): List<Transaction>
    /** Every transaction with a manual needs/wants tag, across all accounts — training data for the needs/wants classifier. */
    suspend fun getAllNeedsWantsTagged(): List<Transaction>
    /** Sets a transaction's category and (optionally backfills) its normalized merchant. */
    suspend fun updateCategorization(id: Long, categoryId: Long?, normalizedMerchant: String?)
    /** All transactions across all accounts not yet marked as transfers, for transfer detection. */
    suspend fun getAllNonTransfer(): List<Transaction>
    /** Reactive stream of [getAllNonTransfer], for reports that must reflect category/tag edits live. */
    fun observeAllNonTransfer(): Flow<List<Transaction>>
    /** Marks two transactions as a linked transfer pair (isTransfer=true, transferPairId cross-set). */
    suspend fun linkTransfer(idA: Long, idB: Long)
    /**
     * Assigns [categoryId] (or clears it, when null) to every transaction in [ids]. This is the
     * manual "apply category" UI action — it always marks the affected transactions'
     * [Transaction.categoryManuallySet] as true. Automatic (rule/classifier) categorization must
     * use [updateCategorization] instead, which never touches that flag.
     */
    suspend fun bulkSetCategory(ids: List<Long>, categoryId: Long?)
    /**
     * Sets (or clears, when null) a transaction's independent needs/wants tag. [manuallySet]
     * records whether this is a user-driven choice ([Transaction.needsWantsManuallySet]): the
     * manual UI action must pass true, automatic classification must pass false.
     */
    suspend fun setNeedsWantsTag(id: Long, tag: NeedsWants?, manuallySet: Boolean)
    /** Reassigns every transaction on [categoryId] to Uncategorized — used before deleting a category. */
    suspend fun clearCategory(categoryId: Long)
    /**
     * Ids of every non-transfer transaction "similar" to any of [referenceIds] (excluding the
     * reference ids themselves): the same signed amount, and either the same normalized merchant
     * (when the reference has one) or the same account. Backs the manual "also apply to similar
     * transactions" toggle so a single categorization can be extended to other occurrences of the
     * same recurring transaction.
     */
    suspend fun findSimilarTransactionIds(referenceIds: List<Long>): List<Long>
}

interface ImportBatchRepository {
    suspend fun insert(batch: ImportBatch): Long
    suspend fun existsByChecksum(checksum: String): Boolean
    suspend fun getById(id: Long): ImportBatch?
}

interface BankProfileRepository {
    suspend fun upsert(profile: BankProfile): Long
    suspend fun getById(id: Long): BankProfile?
    suspend fun getAll(): List<BankProfile>
}

interface CategoryRepository {
    suspend fun upsert(category: Category): Long
    suspend fun getById(id: Long): Category?
    suspend fun getAll(): List<Category>
    fun observeAll(): Flow<List<Category>>
    suspend fun delete(id: Long)
    suspend fun count(): Int
}

interface WidgetConfigRepository {
    suspend fun upsert(widget: WidgetConfig): Long
    fun observeAll(): Flow<List<WidgetConfig>>
    suspend fun count(): Int
    suspend fun delete(id: Long)
    suspend fun updatePosition(id: Long, position: Int)
}

interface CategoryRuleRepository {
    suspend fun upsert(rule: CategoryRule): Long
    suspend fun getById(id: Long): CategoryRule?
    /** All enabled rules, ordered highest-priority first (ties broken by id ascending). */
    suspend fun getAllOrderedByPriority(): List<CategoryRule>
    /** Every rule, enabled or not — for faithful backup/export. */
    suspend fun getAll(): List<CategoryRule>
    /** The enabled MERCHANT rule for an exact normalized-merchant pattern, if any. */
    suspend fun findMerchantRule(pattern: String): CategoryRule?
    suspend fun delete(id: Long)
}
