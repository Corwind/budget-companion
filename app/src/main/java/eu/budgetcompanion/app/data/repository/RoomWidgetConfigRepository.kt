package eu.budgetcompanion.app.data.repository

import eu.budgetcompanion.app.data.db.WidgetConfigDao
import eu.budgetcompanion.app.data.db.toDomain
import eu.budgetcompanion.app.data.db.toEntity
import eu.budgetcompanion.app.domain.model.WidgetConfig
import eu.budgetcompanion.app.domain.repository.WidgetConfigRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomWidgetConfigRepository(private val dao: WidgetConfigDao) : WidgetConfigRepository {

    override suspend fun upsert(widget: WidgetConfig): Long = dao.upsert(widget.toEntity())

    override fun observeAll(): Flow<List<WidgetConfig>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun count(): Int = dao.count()

    override suspend fun delete(id: Long) = dao.delete(id)

    override suspend fun updatePosition(id: Long, position: Int) = dao.updatePosition(id, position)
}
