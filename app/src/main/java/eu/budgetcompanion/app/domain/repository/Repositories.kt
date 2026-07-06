package eu.budgetcompanion.app.domain.repository

import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.ImportBatch
import eu.budgetcompanion.app.domain.model.Transaction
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
    fun observeByAccount(accountId: Long): Flow<List<Transaction>>
    /** All dedup keys already stored for an account, for per-transaction dedup. */
    suspend fun existingDedupKeys(accountId: Long): Set<String>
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
