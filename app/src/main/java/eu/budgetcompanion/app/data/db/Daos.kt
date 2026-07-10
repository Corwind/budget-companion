package eu.budgetcompanion.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(account: AccountEntity): Long

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts ORDER BY name")
    suspend fun getAll(): List<AccountEntity>

    @Query("SELECT * FROM accounts ORDER BY name")
    fun observeAll(): Flow<List<AccountEntity>>
}

@Dao
interface TransactionDao {
    @Insert
    suspend fun insertAll(transactions: List<TransactionEntity>): List<Long>

    @Query("SELECT * FROM transactions WHERE accountId = :accountId ORDER BY dateEpochDay DESC, id DESC")
    suspend fun getByAccount(accountId: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE accountId = :accountId ORDER BY dateEpochDay DESC, id DESC")
    fun observeByAccount(accountId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT dedupKey FROM transactions WHERE accountId = :accountId")
    suspend fun dedupKeys(accountId: Long): List<String>

    @Query(
        "SELECT * FROM transactions WHERE accountId = :accountId AND categoryId IS NULL " +
            "ORDER BY dateEpochDay DESC, id DESC",
    )
    suspend fun getUncategorized(accountId: Long): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE accountId = :accountId AND categoryManuallySet = 0 " +
            "ORDER BY dateEpochDay DESC, id DESC",
    )
    suspend fun getAutoCategorizable(accountId: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE categoryId IS NOT NULL")
    suspend fun getAllCategorized(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE needsWantsTag IS NOT NULL")
    suspend fun getAllNeedsWantsTagged(): List<TransactionEntity>

    @Query("UPDATE transactions SET categoryId = :categoryId, normalizedMerchant = :normalizedMerchant WHERE id = :id")
    suspend fun updateCategorization(id: Long, categoryId: Long?, normalizedMerchant: String?)

    @Query("SELECT * FROM transactions WHERE isTransfer = 0 ORDER BY dateEpochDay DESC, id DESC")
    suspend fun getAllNonTransfer(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE isTransfer = 0 ORDER BY dateEpochDay DESC, id DESC")
    fun observeAllNonTransfer(): Flow<List<TransactionEntity>>

    @Query("UPDATE transactions SET isTransfer = 1, transferPairId = :pairId WHERE id = :id")
    suspend fun setTransfer(id: Long, pairId: Long)

    /** Manual multi-select "apply category" UI action — always marks the assignment as user-chosen. */
    @Query("UPDATE transactions SET categoryId = :categoryId, categoryManuallySet = 1 WHERE id IN (:ids)")
    suspend fun bulkSetCategory(ids: List<Long>, categoryId: Long?)

    @Query("UPDATE transactions SET needsWantsTag = :tag, needsWantsManuallySet = :manuallySet WHERE id = :id")
    suspend fun setNeedsWantsTag(id: Long, tag: String?, manuallySet: Boolean)

    @Query("UPDATE transactions SET categoryId = NULL WHERE categoryId = :categoryId")
    suspend fun clearCategory(categoryId: Long)
}

@Dao
interface CategoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(category: CategoryEntity): Long

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories ORDER BY name")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories ORDER BY name")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int
}

@Dao
interface CategoryRuleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: CategoryRuleEntity): Long

    @Query("SELECT * FROM category_rules WHERE id = :id")
    suspend fun getById(id: Long): CategoryRuleEntity?

    @Query("SELECT * FROM category_rules WHERE enabled = 1 ORDER BY priority DESC, id ASC")
    suspend fun getAllEnabledOrderedByPriority(): List<CategoryRuleEntity>

    @Query("SELECT * FROM category_rules ORDER BY id ASC")
    suspend fun getAll(): List<CategoryRuleEntity>

    @Query("SELECT * FROM category_rules WHERE matcherType = 'MERCHANT' AND enabled = 1 AND pattern = :pattern LIMIT 1")
    suspend fun findMerchantRule(pattern: String): CategoryRuleEntity?

    @Query("DELETE FROM category_rules WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ImportBatchDao {
    @Insert
    suspend fun insert(batch: ImportBatchEntity): Long

    @Query("SELECT COUNT(*) FROM import_batches WHERE checksum = :checksum")
    suspend fun countByChecksum(checksum: String): Int

    @Query("SELECT * FROM import_batches WHERE id = :id")
    suspend fun getById(id: Long): ImportBatchEntity?
}

@Dao
interface WidgetConfigDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(widget: WidgetConfigEntity): Long

    @Query("SELECT * FROM widget_configs ORDER BY position")
    fun observeAll(): Flow<List<WidgetConfigEntity>>

    @Query("SELECT COUNT(*) FROM widget_configs")
    suspend fun count(): Int

    @Query("DELETE FROM widget_configs WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE widget_configs SET position = :position WHERE id = :id")
    suspend fun updatePosition(id: Long, position: Int)
}

@Dao
interface BankProfileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: BankProfileEntity): Long

    @Query("SELECT * FROM bank_profiles WHERE id = :id")
    suspend fun getById(id: Long): BankProfileEntity?

    @Query("SELECT * FROM bank_profiles ORDER BY bankName")
    suspend fun getAll(): List<BankProfileEntity>
}
