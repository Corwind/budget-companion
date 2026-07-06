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

    @Query("SELECT * FROM transactions WHERE accountId = :accountId ORDER BY dateEpochDay DESC, id DESC")
    fun observeByAccount(accountId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT dedupKey FROM transactions WHERE accountId = :accountId")
    suspend fun dedupKeys(accountId: Long): List<String>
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
interface BankProfileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: BankProfileEntity): Long

    @Query("SELECT * FROM bank_profiles WHERE id = :id")
    suspend fun getById(id: Long): BankProfileEntity?

    @Query("SELECT * FROM bank_profiles ORDER BY bankName")
    suspend fun getAll(): List<BankProfileEntity>
}
