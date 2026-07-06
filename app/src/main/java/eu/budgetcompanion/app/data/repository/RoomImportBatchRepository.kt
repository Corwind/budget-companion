package eu.budgetcompanion.app.data.repository

import eu.budgetcompanion.app.data.db.ImportBatchDao
import eu.budgetcompanion.app.data.db.toDomain
import eu.budgetcompanion.app.data.db.toEntity
import eu.budgetcompanion.app.domain.model.ImportBatch
import eu.budgetcompanion.app.domain.repository.ImportBatchRepository

class RoomImportBatchRepository(private val dao: ImportBatchDao) : ImportBatchRepository {

    override suspend fun insert(batch: ImportBatch): Long = dao.insert(batch.toEntity())

    override suspend fun existsByChecksum(checksum: String): Boolean =
        dao.countByChecksum(checksum) > 0

    override suspend fun getById(id: Long): ImportBatch? = dao.getById(id)?.toDomain()
}
