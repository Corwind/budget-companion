package eu.budgetcompanion.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.db.AppDatabase
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomTransactionCategorizationTest {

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
    fun getUncategorized_returnsOnlyNullCategoryRows_dateDescOrder() = runTest {
        val ids = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "old-uncategorized", categoryId = null, dedupKey = "1"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 3, 1), amountCents = 2, rawDescription = "new-uncategorized", categoryId = null, dedupKey = "2"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 2, 1), amountCents = 3, rawDescription = "categorized", categoryId = 5L, dedupKey = "3"),
            ),
        )

        val uncategorized = repository.getUncategorized(accountId)

        assertThat(uncategorized.map { it.rawDescription }).containsExactly("new-uncategorized", "old-uncategorized").inOrder()
        assertThat(uncategorized.map { it.id }).containsExactly(ids[1], ids[0]).inOrder()
    }

    @Test
    fun getUncategorized_emptyWhenAllCategorized() = runTest {
        repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "a", categoryId = 1L, dedupKey = "1"),
            ),
        )

        assertThat(repository.getUncategorized(accountId)).isEmpty()
    }

    @Test
    fun getAutoCategorizable_includesNeverCategorizedAndPreviouslyAutoAssignedRows() = runTest {
        val ids = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "never-categorized", categoryId = null, dedupKey = "1"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 2, 1), amountCents = 2, rawDescription = "auto-assigned", categoryId = 5L, categoryManuallySet = false, dedupKey = "2"),
            ),
        )

        val autoCategorizable = repository.getAutoCategorizable(accountId)

        assertThat(autoCategorizable.map { it.id }).containsExactly(ids[1], ids[0]).inOrder()
    }

    @Test
    fun getAutoCategorizable_excludesManuallyCategorizedRows() = runTest {
        val ids = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "manually-categorized", categoryId = 5L, categoryManuallySet = true, dedupKey = "1"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 2), amountCents = 2, rawDescription = "never-categorized", categoryId = null, dedupKey = "2"),
            ),
        )

        val autoCategorizable = repository.getAutoCategorizable(accountId)

        assertThat(autoCategorizable.map { it.id }).containsExactly(ids[1])
    }

    @Test
    fun updateCategorization_setsCategoryIdAndNormalizedMerchant() = runTest {
        val id = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "STARBUCKS #123", dedupKey = "1"),
            ),
        ).single()

        repository.updateCategorization(id, categoryId = 9L, normalizedMerchant = "Starbucks")

        val reloaded = repository.getByAccount(accountId).single { it.id == id }
        assertThat(reloaded.categoryId).isEqualTo(9L)
        assertThat(reloaded.normalizedMerchant).isEqualTo("Starbucks")
    }

    @Test
    fun updateCategorization_canClearCategoryIdAndMerchantWithNulls() = runTest {
        val id = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "x", normalizedMerchant = "X", categoryId = 3L, dedupKey = "1"),
            ),
        ).single()

        repository.updateCategorization(id, categoryId = null, normalizedMerchant = null)

        val reloaded = repository.getByAccount(accountId).single { it.id == id }
        assertThat(reloaded.categoryId).isNull()
        assertThat(reloaded.normalizedMerchant).isNull()
    }

    @Test
    fun updateCategorization_automaticPath_neverSetsCategoryManuallySet() = runTest {
        val id = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "x", dedupKey = "1"),
            ),
        ).single()

        repository.updateCategorization(id, categoryId = 9L, normalizedMerchant = "Starbucks")

        val reloaded = repository.getByAccount(accountId).single { it.id == id }
        assertThat(reloaded.categoryManuallySet).isFalse()
    }

    @Test
    fun bulkSetCategory_marksAffectedRowsAsManuallySet() = runTest {
        val ids = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "a", dedupKey = "1"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 2), amountCents = 2, rawDescription = "b", dedupKey = "2"),
            ),
        )

        repository.bulkSetCategory(ids, 4L)

        val reloaded = repository.getByAccount(accountId)
        assertThat(reloaded.all { it.categoryManuallySet }).isTrue()
        assertThat(reloaded.all { it.categoryId == 4L }).isTrue()
    }

    @Test
    fun setNeedsWantsTag_manualCall_setsNeedsWantsManuallySet() = runTest {
        val id = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "a", dedupKey = "1"),
            ),
        ).single()

        repository.setNeedsWantsTag(id, NeedsWants.NEEDS, manuallySet = true)

        val reloaded = repository.getByAccount(accountId).single()
        assertThat(reloaded.needsWantsTag).isEqualTo(NeedsWants.NEEDS)
        assertThat(reloaded.needsWantsManuallySet).isTrue()
    }

    @Test
    fun setNeedsWantsTag_automaticCall_doesNotSetNeedsWantsManuallySet() = runTest {
        val id = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "a", dedupKey = "1"),
            ),
        ).single()

        repository.setNeedsWantsTag(id, NeedsWants.WANTS, manuallySet = false)

        val reloaded = repository.getByAccount(accountId).single()
        assertThat(reloaded.needsWantsTag).isEqualTo(NeedsWants.WANTS)
        assertThat(reloaded.needsWantsManuallySet).isFalse()
    }
}
