package eu.budgetcompanion.app.data.repository

import eu.budgetcompanion.app.data.db.CategoryDao
import eu.budgetcompanion.app.data.db.toDomain
import eu.budgetcompanion.app.data.db.toEntity
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomCategoryRepository(private val dao: CategoryDao) : CategoryRepository {

    override suspend fun upsert(category: Category): Long = dao.upsert(category.toEntity())

    override suspend fun getById(id: Long): Category? = dao.getById(id)?.toDomain()

    override suspend fun getAll(): List<Category> = dao.getAll().map { it.toDomain() }

    override fun observeAll(): Flow<List<Category>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun count(): Int = dao.count()
}
