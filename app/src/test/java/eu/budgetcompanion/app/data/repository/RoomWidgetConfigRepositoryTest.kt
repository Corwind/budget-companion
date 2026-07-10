package eu.budgetcompanion.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.db.AppDatabase
import eu.budgetcompanion.app.domain.model.WidgetConfig
import eu.budgetcompanion.app.domain.model.WidgetType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomWidgetConfigRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: RoomWidgetConfigRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomWidgetConfigRepository(db.widgetConfigDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun observeAll_ordersByPosition() = runTest {
        repository.upsert(WidgetConfig(type = WidgetType.TEXT_MONTHLY, position = 2))
        repository.upsert(WidgetConfig(type = WidgetType.PIE_CATEGORY, position = 0))
        repository.upsert(WidgetConfig(type = WidgetType.BAR_CATEGORY, position = 1))

        val ordered = repository.observeAll().first()

        assertThat(ordered.map { it.type }).containsExactly(
            WidgetType.PIE_CATEGORY, WidgetType.BAR_CATEGORY, WidgetType.TEXT_MONTHLY,
        ).inOrder()
    }

    @Test
    fun count_reflectsInsertedRows() = runTest {
        assertThat(repository.count()).isEqualTo(0)

        repository.upsert(WidgetConfig(type = WidgetType.PIE_CATEGORY, position = 0))

        assertThat(repository.count()).isEqualTo(1)
    }

    @Test
    fun delete_removesExactlyOneWidget() = runTest {
        val keepId = repository.upsert(WidgetConfig(type = WidgetType.PIE_CATEGORY, position = 0))
        val removeId = repository.upsert(WidgetConfig(type = WidgetType.BAR_CATEGORY, position = 1))

        repository.delete(removeId)

        val remaining = repository.observeAll().first()
        assertThat(remaining.map { it.id }).containsExactly(keepId)
    }

    @Test
    fun updatePosition_reordersWidgets() = runTest {
        val first = repository.upsert(WidgetConfig(type = WidgetType.PIE_CATEGORY, position = 0))
        val second = repository.upsert(WidgetConfig(type = WidgetType.BAR_CATEGORY, position = 1))

        repository.updatePosition(first, 5)
        repository.updatePosition(second, 0)

        val ordered = repository.observeAll().first()
        assertThat(ordered.map { it.id }).containsExactly(second, first).inOrder()
    }
}
