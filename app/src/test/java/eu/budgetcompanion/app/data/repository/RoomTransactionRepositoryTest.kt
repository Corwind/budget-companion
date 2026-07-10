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
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomTransactionRepositoryTest {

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
    fun insertThenGet_preservesAllFieldsIncludingSignedAmountAndNullables() = runTest {
        val ids = repository.insertAll(
            listOf(
                Transaction(
                    accountId = accountId,
                    date = LocalDate.of(2026, 2, 15),
                    amountCents = -12345,
                    rawDescription = "GROCERY",
                    normalizedMerchant = "Grocery",
                    categoryId = 7L,
                    isTransfer = true,
                    transferPairId = 42L,
                    sourceBatchId = 3L,
                    dedupKey = "k1",
                ),
            ),
        )

        val loaded = repository.getByAccount(accountId)

        assertThat(loaded).containsExactly(
            Transaction(
                id = ids.single(),
                accountId = accountId,
                date = LocalDate.of(2026, 2, 15),
                amountCents = -12345,
                rawDescription = "GROCERY",
                normalizedMerchant = "Grocery",
                categoryId = 7L,
                isTransfer = true,
                transferPairId = 42L,
                sourceBatchId = 3L,
                dedupKey = "k1",
            ),
        )
    }

    @Test
    fun insert_preservesNullDefaultsAndPositiveAmount() = runTest {
        repository.insertAll(
            listOf(
                Transaction(
                    accountId = accountId,
                    date = LocalDate.of(2026, 1, 1),
                    amountCents = 5000,
                    rawDescription = "SALARY",
                    dedupKey = "k",
                ),
            ),
        )

        val loaded = repository.getByAccount(accountId).single()

        assertThat(loaded.amountCents).isEqualTo(5000)
        assertThat(loaded.normalizedMerchant).isNull()
        assertThat(loaded.categoryId).isNull()
        assertThat(loaded.transferPairId).isNull()
        assertThat(loaded.sourceBatchId).isNull()
        assertThat(loaded.isTransfer).isFalse()
    }

    @Test
    fun insertAll_returnsGeneratedRowIds() = runTest {
        val ids = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "a", dedupKey = "a"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 2), amountCents = 2, rawDescription = "b", dedupKey = "b"),
            ),
        )

        assertThat(ids).hasSize(2)
        assertThat(ids.toSet()).hasSize(2)
    }

    @Test
    fun getByAccount_ordersByDateDesc() = runTest {
        repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "old", dedupKey = "1"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 3, 1), amountCents = 2, rawDescription = "new", dedupKey = "2"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 2, 1), amountCents = 3, rawDescription = "mid", dedupKey = "3"),
            ),
        )

        assertThat(repository.getByAccount(accountId).map { it.rawDescription })
            .containsExactly("new", "mid", "old").inOrder()
    }

    @Test
    fun getById_returnsTheMatchingTransaction() = runTest {
        val ids = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = -500, rawDescription = "one", dedupKey = "1"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 2), amountCents = -600, rawDescription = "two", dedupKey = "2"),
            ),
        )

        val loaded = repository.getById(ids[1])

        assertThat(loaded?.rawDescription).isEqualTo("two")
    }

    @Test
    fun getById_returnsNullWhenNoTransactionHasThatId() = runTest {
        assertThat(repository.getById(999L)).isNull()
    }

    @Test
    fun getByAccount_filtersByAccount() = runTest {
        val otherAccount = RoomAccountRepository(db.accountDao())
            .upsert(Account(name = "Other", type = AccountType.CASH))
        repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "mine", dedupKey = "1"),
                Transaction(accountId = otherAccount, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "theirs", dedupKey = "2"),
            ),
        )

        assertThat(repository.getByAccount(accountId).map { it.rawDescription })
            .containsExactly("mine")
    }

    @Test
    fun existingDedupKeys_returnsKeysForAccount() = runTest {
        repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "a", dedupKey = "key-a"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 2), amountCents = 2, rawDescription = "b", dedupKey = "key-b"),
            ),
        )

        assertThat(repository.existingDedupKeys(accountId)).containsExactly("key-a", "key-b")
    }

    @Test
    fun existingDedupKeys_emptyWhenNone() = runTest {
        assertThat(repository.existingDedupKeys(accountId)).isEmpty()
    }

    @Test
    fun observeByAccount_emitsCurrentData() = runTest {
        repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "x", dedupKey = "x"),
            ),
        )

        val emitted = repository.observeByAccount(accountId).first()

        assertThat(emitted.map { it.rawDescription }).containsExactly("x")
    }

    @Test
    fun getAllNeedsWantsTagged_returnsOnlyTransactionsWithATagAcrossAccounts() = runTest {
        val otherAccount = RoomAccountRepository(db.accountDao())
            .upsert(Account(name = "Other", type = AccountType.CASH))
        val ids = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 1), amountCents = 1, rawDescription = "tagged-here", dedupKey = "1"),
                Transaction(accountId = accountId, date = LocalDate.of(2026, 1, 2), amountCents = 2, rawDescription = "untagged", dedupKey = "2"),
                Transaction(accountId = otherAccount, date = LocalDate.of(2026, 1, 3), amountCents = 3, rawDescription = "tagged-other", dedupKey = "3"),
            ),
        )
        repository.setNeedsWantsTag(ids[0], NeedsWants.NEEDS, manuallySet = true)
        repository.setNeedsWantsTag(ids[2], NeedsWants.WANTS, manuallySet = true)

        val tagged = repository.getAllNeedsWantsTagged()

        assertThat(tagged.map { it.rawDescription to it.needsWantsTag }).containsExactly(
            "tagged-here" to NeedsWants.NEEDS,
            "tagged-other" to NeedsWants.WANTS,
        )
    }

    @Test
    fun insertThenGet_roundTripsNonNullBookedAt() = runTest {
        val bookedAt = LocalDateTime.of(2026, 2, 15, 8, 42, 30)
        val id = repository.insertAll(
            listOf(
                Transaction(
                    accountId = accountId,
                    date = LocalDate.of(2026, 2, 15),
                    bookedAt = bookedAt,
                    amountCents = -100,
                    rawDescription = "x",
                    dedupKey = "k",
                ),
            ),
        ).single()

        val loaded = repository.getByAccount(accountId).single { it.id == id }

        assertThat(loaded.bookedAt).isEqualTo(bookedAt)
    }

    @Test
    fun insertThenGet_roundTripsNullBookedAt() = runTest {
        val id = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 2, 15), amountCents = -100, rawDescription = "x", dedupKey = "k"),
            ),
        ).single()

        val loaded = repository.getByAccount(accountId).single { it.id == id }

        assertThat(loaded.bookedAt).isNull()
    }

    @Test
    fun insertThenGet_roundTripsCategoryAndNeedsWantsManuallySetFlags() = runTest {
        val id = repository.insertAll(
            listOf(
                Transaction(
                    accountId = accountId,
                    date = LocalDate.of(2026, 2, 15),
                    amountCents = -100,
                    rawDescription = "x",
                    dedupKey = "k",
                    categoryManuallySet = true,
                    needsWantsManuallySet = true,
                ),
            ),
        ).single()

        val loaded = repository.getByAccount(accountId).single { it.id == id }

        assertThat(loaded.categoryManuallySet).isTrue()
        assertThat(loaded.needsWantsManuallySet).isTrue()
    }

    @Test
    fun insertThenGet_manualFlagsDefaultToFalse() = runTest {
        val id = repository.insertAll(
            listOf(
                Transaction(accountId = accountId, date = LocalDate.of(2026, 2, 15), amountCents = -100, rawDescription = "x", dedupKey = "k"),
            ),
        ).single()

        val loaded = repository.getByAccount(accountId).single { it.id == id }

        assertThat(loaded.categoryManuallySet).isFalse()
        assertThat(loaded.needsWantsManuallySet).isFalse()
    }

    @Test
    fun findSimilarTransactionIds_matchesSameAmountAndSimilarMerchant() = runTest {
        val otherAccountId = RoomAccountRepository(db.accountDao())
            .upsert(Account(name = "Savings", type = AccountType.SAVINGS))

        fun row(accId: Long, amountCents: Long, merchant: String?, dedupKey: String) = Transaction(
            accountId = accId,
            date = LocalDate.of(2026, 2, 15),
            amountCents = amountCents,
            rawDescription = dedupKey,
            normalizedMerchant = merchant,
            dedupKey = dedupKey,
        )

        val ids = repository.insertAll(
            listOf(
                row(accountId, -500, "NETFLIX", "ref"), // reference
                row(otherAccountId, -500, "NETFLIX", "sameAmountSameMerchantOtherAccount"),
                row(accountId, -500, "SPOTIFY", "sameAmountSameAccountDifferentMerchant"),
                row(otherAccountId, -999, "NETFLIX", "sameMerchantDifferentAmount"),
                row(accountId, -500, null, "sameAmountSameAccountNoMerchant"),
            ),
        )
        val (refId, matchByMerchant, noMatchDifferentMerchantSameAccount, noMatchAmount, noMatchNullMerchantSameAccount) = ids

        val similar = repository.findSimilarTransactionIds(listOf(refId))

        assertThat(similar.toSet()).containsExactly(matchByMerchant)
        assertThat(similar).doesNotContain(refId)
        assertThat(similar).doesNotContain(noMatchAmount)
        assertThat(similar).doesNotContain(noMatchDifferentMerchantSameAccount)
        assertThat(similar).doesNotContain(noMatchNullMerchantSameAccount)
    }

    @Test
    fun findSimilarTransactionIds_sameAccountDifferentMerchantAndDescription_isNotMatched() = runTest {
        fun row(amountCents: Long, description: String, dedupKey: String) = Transaction(
            accountId = accountId,
            date = LocalDate.of(2026, 2, 15),
            amountCents = amountCents,
            rawDescription = description,
            dedupKey = dedupKey,
        )

        val ids = repository.insertAll(
            listOf(
                row(-500, "Rent payment", "ref"),
                row(-500, "Grocery store", "sameAccountSameAmountDifferentEverything"),
            ),
        )
        val (refId, _) = ids

        val similar = repository.findSimilarTransactionIds(listOf(refId))

        assertThat(similar).isEmpty()
    }

    @Test
    fun findSimilarTransactionIds_emptyReferenceListYieldsEmptyResult() = runTest {
        assertThat(repository.findSimilarTransactionIds(emptyList())).isEmpty()
    }
}
