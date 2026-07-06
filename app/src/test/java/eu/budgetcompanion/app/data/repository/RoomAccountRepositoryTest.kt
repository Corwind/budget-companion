package eu.budgetcompanion.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.db.AppDatabase
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomAccountRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: RoomAccountRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomAccountRepository(db.accountDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insertThenGetById_preservesAllFields() = runTest {
        val id = repository.upsert(
            Account(name = "Savings", type = AccountType.SAVINGS, currency = "USD"),
        )

        val loaded = repository.getById(id)

        assertThat(loaded).isEqualTo(
            Account(id = id, name = "Savings", type = AccountType.SAVINGS, currency = "USD"),
        )
    }

    @Test
    fun getById_missing_returnsNull() = runTest {
        assertThat(repository.getById(999)).isNull()
    }

    @Test
    fun upsert_withExistingId_replaces() = runTest {
        val id = repository.upsert(Account(name = "Old", type = AccountType.CHECKING))

        repository.upsert(Account(id = id, name = "New", type = AccountType.CARD))

        assertThat(repository.getById(id))
            .isEqualTo(Account(id = id, name = "New", type = AccountType.CARD))
        assertThat(repository.getAll()).hasSize(1)
    }

    @Test
    fun getAll_ordersByName() = runTest {
        repository.upsert(Account(name = "Zebra", type = AccountType.CASH))
        repository.upsert(Account(name = "Alpha", type = AccountType.CHECKING))

        assertThat(repository.getAll().map { it.name })
            .containsExactly("Alpha", "Zebra").inOrder()
    }

    @Test
    fun observeAll_emitsCurrentData() = runTest {
        val id = repository.upsert(Account(name = "Main", type = AccountType.OTHER))

        val emitted = repository.observeAll().first()

        assertThat(emitted).containsExactly(
            Account(id = id, name = "Main", type = AccountType.OTHER),
        )
    }
}
