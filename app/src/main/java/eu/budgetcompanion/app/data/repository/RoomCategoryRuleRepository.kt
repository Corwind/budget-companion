package eu.budgetcompanion.app.data.repository

import eu.budgetcompanion.app.data.db.CategoryRuleDao
import eu.budgetcompanion.app.data.db.toDomain
import eu.budgetcompanion.app.data.db.toEntity
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.repository.CategoryRuleRepository

class RoomCategoryRuleRepository(private val dao: CategoryRuleDao) : CategoryRuleRepository {

    override suspend fun upsert(rule: CategoryRule): Long = dao.upsert(rule.toEntity())

    override suspend fun getById(id: Long): CategoryRule? = dao.getById(id)?.toDomain()

    override suspend fun getAllOrderedByPriority(): List<CategoryRule> =
        dao.getAllEnabledOrderedByPriority().map { it.toDomain() }

    override suspend fun getAll(): List<CategoryRule> = dao.getAll().map { it.toDomain() }

    override suspend fun findMerchantRule(pattern: String): CategoryRule? =
        dao.findMerchantRule(pattern)?.toDomain()

    override suspend fun delete(id: Long) = dao.delete(id)
}
