package eu.budgetcompanion.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.db.AppDatabase
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.CategoryType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomCategoryRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: RoomCategoryRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomCategoryRepository(db.categoryDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun upsertThenGetById_roundTripsAllTypesAndNullParentId() = runTest {
        for (type in CategoryType.values()) {
            val id = repository.upsert(Category(name = "Cat-$type", type = type, parentId = null))

            val loaded = repository.getById(id)

            assertThat(loaded).isEqualTo(Category(id = id, name = "Cat-$type", type = type, parentId = null))
        }
    }

    @Test
    fun upsertThenGetById_roundTripsNonNullParentId() = runTest {
        val parentId = repository.upsert(Category(name = "Parent", type = CategoryType.NECESSARY))

        val childId = repository.upsert(Category(name = "Child", type = CategoryType.NECESSARY, parentId = parentId))

        val loaded = repository.getById(childId)
        assertThat(loaded?.parentId).isEqualTo(parentId)
    }

    @Test
    fun getById_returnsNullWhenMissing() = runTest {
        assertThat(repository.getById(999L)).isNull()
    }

    @Test
    fun count_reflectsInsertedRows() = runTest {
        assertThat(repository.count()).isEqualTo(0)

        repository.upsert(Category(name = "A", type = CategoryType.INCOME))
        repository.upsert(Category(name = "B", type = CategoryType.SAVINGS))

        assertThat(repository.count()).isEqualTo(2)
    }

    @Test
    fun delete_removesRow() = runTest {
        val id = repository.upsert(Category(name = "Gone", type = CategoryType.TRANSFER))

        repository.delete(id)

        assertThat(repository.getById(id)).isNull()
        assertThat(repository.count()).isEqualTo(0)
    }

    @Test
    fun getAll_ordersByName() = runTest {
        repository.upsert(Category(name = "Zebra", type = CategoryType.UNNECESSARY))
        repository.upsert(Category(name = "Apple", type = CategoryType.UNNECESSARY))
        repository.upsert(Category(name = "Mango", type = CategoryType.UNNECESSARY))

        val names = repository.getAll().map { it.name }

        assertThat(names).containsExactly("Apple", "Mango", "Zebra").inOrder()
    }

    @Test
    fun observeAll_emitsCurrentData() = runTest {
        repository.upsert(Category(name = "Solo", type = CategoryType.NECESSARY))

        val emitted = repository.observeAll().first()

        assertThat(emitted.map { it.name }).containsExactly("Solo")
    }
}
