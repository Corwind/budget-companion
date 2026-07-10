package eu.budgetcompanion.app.data.repository

import eu.budgetcompanion.app.data.db.TransactionDao
import eu.budgetcompanion.app.data.db.toDomain
import eu.budgetcompanion.app.data.db.toEntity
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomTransactionRepository(private val dao: TransactionDao) : TransactionRepository {

    override suspend fun insertAll(transactions: List<Transaction>): List<Long> =
        dao.insertAll(transactions.map { it.toEntity() })

    override suspend fun getByAccount(accountId: Long): List<Transaction> =
        dao.getByAccount(accountId).map { it.toDomain() }

    override suspend fun getById(id: Long): Transaction? =
        dao.getById(id)?.toDomain()

    override fun observeByAccount(accountId: Long): Flow<List<Transaction>> =
        dao.observeByAccount(accountId).map { list -> list.map { it.toDomain() } }

    override suspend fun existingDedupKeys(accountId: Long): Set<String> =
        dao.dedupKeys(accountId).toSet()

    override suspend fun getUncategorized(accountId: Long): List<Transaction> =
        dao.getUncategorized(accountId).map { it.toDomain() }

    override suspend fun getAutoCategorizable(accountId: Long): List<Transaction> =
        dao.getAutoCategorizable(accountId).map { it.toDomain() }

    override suspend fun getAllCategorized(): List<Transaction> =
        dao.getAllCategorized().map { it.toDomain() }

    override suspend fun getAllNeedsWantsTagged(): List<Transaction> =
        dao.getAllNeedsWantsTagged().map { it.toDomain() }

    override suspend fun updateCategorization(id: Long, categoryId: Long?, normalizedMerchant: String?) =
        dao.updateCategorization(id, categoryId, normalizedMerchant)

    override suspend fun getAllNonTransfer(): List<Transaction> =
        dao.getAllNonTransfer().map { it.toDomain() }

    override fun observeAllNonTransfer(): Flow<List<Transaction>> =
        dao.observeAllNonTransfer().map { list -> list.map { it.toDomain() } }

    override suspend fun linkTransfer(idA: Long, idB: Long) {
        dao.setTransfer(idA, idB)
        dao.setTransfer(idB, idA)
    }

    override suspend fun bulkSetCategory(ids: List<Long>, categoryId: Long?) {
        if (ids.isEmpty()) return
        dao.bulkSetCategory(ids, categoryId)
    }

    override suspend fun setNeedsWantsTag(id: Long, tag: NeedsWants?, manuallySet: Boolean) =
        dao.setNeedsWantsTag(id, tag?.name, manuallySet)

    override suspend fun clearCategory(categoryId: Long) = dao.clearCategory(categoryId)

    override suspend fun findSimilarTransactionIds(referenceIds: List<Long>): List<Long> {
        if (referenceIds.isEmpty()) return emptyList()
        val referenceIdSet = referenceIds.toSet()
        val all = dao.getAllNonTransfer().map { it.toDomain() }
        val refs = all.filter { it.id in referenceIdSet }
        if (refs.isEmpty()) return emptyList()
        return all
            .filter { tx ->
                tx.id !in referenceIdSet &&
                    refs.any { ref ->
                        tx.amountCents == ref.amountCents &&
                            (
                                (ref.normalizedMerchant != null && tx.normalizedMerchant == ref.normalizedMerchant) ||
                                    tx.accountId == ref.accountId
                                )
                    }
            }
            .map { it.id }
    }
}
