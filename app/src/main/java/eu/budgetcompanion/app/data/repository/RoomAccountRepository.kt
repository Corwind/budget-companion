package eu.budgetcompanion.app.data.repository

import eu.budgetcompanion.app.data.db.AccountDao
import eu.budgetcompanion.app.data.db.toDomain
import eu.budgetcompanion.app.data.db.toEntity
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.repository.AccountRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomAccountRepository(private val dao: AccountDao) : AccountRepository {

    override suspend fun upsert(account: Account): Long = dao.upsert(account.toEntity())

    override suspend fun getById(id: Long): Account? = dao.getById(id)?.toDomain()

    override suspend fun getAll(): List<Account> = dao.getAll().map { it.toDomain() }

    override fun observeAll(): Flow<List<Account>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }
}
