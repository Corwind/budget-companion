package eu.budgetcompanion.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.db.AppDatabase
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomTransactionTransferTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: RoomTransactionRepository
    private var accountId: Long = 0

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomTransactionRepository(db.transactionDao())
        accountId = RoomAccountRepository(db.accountDao())
            .upsert(Account(name = "Checking", type = AccountType.CHECKING))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun getAllNonTransfer_excludesTransferRowsAndOrdersMostRecentFirst() = runTest {
        val otherAccount = RoomAccountRepository(db.accountDao())
            .upsert(Account(name = "Savings", type = AccountType.SAVINGS))

        val ids = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 5), amountCents = 1, rawDescription = "a", isTransfer = false, dedupKey = "a"),
                Transaction(accountId = otherAccount, date = LocalDate.of(2026, 1, 1), amountCents = 2, rawDescription = "b", isTransfer = false, dedupKey = "b"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 5), amountCents = 3, rawDescription = "c", isTransfer = false, dedupKey = "c"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 4, rawDescription = "transfer", isTransfer = true, dedupKey = "d"),
            ),
        )

        val result = repository.getAllNonTransfer()

        // Most-recent-first: same-date ties ("a"/"c") broken by id descending.
        assertThat(result.map { it.rawDescription }).containsExactly("c", "a", "b").inOrder()
        assertThat(result.map { it.id }).doesNotContain(ids[3])
    }

    @Test
    fun linkTransfer_setsIsTransferAndCrossLinksPairIdsOnBothRows() = runTest {
        val ids = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = -1000, rawDescription = "out", isTransfer = false, dedupKey = "out"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 2), amountCents = 1000, rawDescription = "in", isTransfer = false, dedupKey = "in"),
            ),
        )
        val (outId, inId) = ids

        repository.linkTransfer(outId, inId)

        val loaded = repository.getByAccount(accountId).associateBy { it.id }
        assertThat(loaded.getValue(outId).isTransfer).isTrue()
        assertThat(loaded.getValue(inId).isTransfer).isTrue()
        assertThat(loaded.getValue(outId).transferPairId).isEqualTo(inId)
        assertThat(loaded.getValue(inId).transferPairId).isEqualTo(outId)
    }

    @Test
    fun linkTransfer_removesBothRowsFromGetAllNonTransfer() = runTest {
        val ids = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = -1000, rawDescription = "out", isTransfer = false, dedupKey = "out"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 2), amountCents = 1000, rawDescription = "in", isTransfer = false, dedupKey = "in"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 3), amountCents = 5, rawDescription = "other", isTransfer = false, dedupKey = "other"),
            ),
        )
        val (outId, inId) = ids

        repository.linkTransfer(outId, inId)

        assertThat(repository.getAllNonTransfer().map { it.rawDescription }).containsExactly("other")
    }
}
