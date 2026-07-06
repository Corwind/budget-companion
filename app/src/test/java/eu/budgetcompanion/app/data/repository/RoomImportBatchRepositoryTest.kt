package eu.budgetcompanion.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.db.AppDatabase
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.ImportBatch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomImportBatchRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: RoomImportBatchRepository
    private var accountId: Long = 0

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomImportBatchRepository(db.importBatchDao())
        accountId = RoomAccountRepository(db.accountDao())
            .upsert(Account(name = "Checking", type = AccountType.CHECKING))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insertThenGetById_preservesAllFields() = runTest {
        val id = repository.insert(
            ImportBatch(
                accountId = accountId,
                fileName = "jan.csv",
                importedAtEpochMs = 1_700_000_000_000L,
                checksum = "abc123",
                bankProfileId = 5L,
                rowCount = 42,
            ),
        )

        assertThat(repository.getById(id)).isEqualTo(
            ImportBatch(
                id = id,
                accountId = accountId,
                fileName = "jan.csv",
                importedAtEpochMs = 1_700_000_000_000L,
                checksum = "abc123",
                bankProfileId = 5L,
                rowCount = 42,
            ),
        )
    }

    @Test
    fun insert_preservesNullBankProfileId() = runTest {
        val id = repository.insert(
            ImportBatch(
                accountId = accountId,
                fileName = "f.csv",
                importedAtEpochMs = 1L,
                checksum = "c",
                rowCount = 0,
            ),
        )

        assertThat(repository.getById(id)?.bankProfileId).isNull()
    }

    @Test
    fun getById_missing_returnsNull() = runTest {
        assertThat(repository.getById(999)).isNull()
    }

    @Test
    fun existsByChecksum_trueWhenPresent() = runTest {
        repository.insert(
            ImportBatch(accountId = accountId, fileName = "f", importedAtEpochMs = 1L, checksum = "sum", rowCount = 1),
        )

        assertThat(repository.existsByChecksum("sum")).isTrue()
    }

    @Test
    fun existsByChecksum_falseWhenAbsent() = runTest {
        assertThat(repository.existsByChecksum("missing")).isFalse()
    }
}
