package eu.budgetcompanion.app.data.repository

import eu.budgetcompanion.app.data.db.BankProfileDao
import eu.budgetcompanion.app.data.db.toDomain
import eu.budgetcompanion.app.data.db.toEntity
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.repository.BankProfileRepository

class RoomBankProfileRepository(private val dao: BankProfileDao) : BankProfileRepository {

    override suspend fun upsert(profile: BankProfile): Long = dao.upsert(profile.toEntity())

    override suspend fun getById(id: Long): BankProfile? = dao.getById(id)?.toDomain()

    override suspend fun getAll(): List<BankProfile> = dao.getAll().map { it.toDomain() }
}
