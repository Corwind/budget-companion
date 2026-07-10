package eu.budgetcompanion.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.db.AppDatabase
import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomBankProfileRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: RoomBankProfileRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomBankProfileRepository(db.bankProfileDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun upsertThenGetById_preservesAllFieldsIncludingCharsAndGrouping() = runTest {
        val id = repository.upsert(
            BankProfile(
                bankName = "MyBank",
                delimiter = ';',
                decimalSeparator = ',',
                groupingSeparator = '.',
                dateFormat = "dd/MM/yyyy",
                charset = "ISO-8859-1",
                hasHeader = false,
                amountMode = AmountMode.SEPARATE_DEBIT_CREDIT,
                dateColumn = 0,
                descriptionColumn = 1,
                amountColumn = null,
                debitColumn = 2,
                creditColumn = 3,
            ),
        )

        assertThat(repository.getById(id)).isEqualTo(
            BankProfile(
                id = id,
                bankName = "MyBank",
                delimiter = ';',
                decimalSeparator = ',',
                groupingSeparator = '.',
                dateFormat = "dd/MM/yyyy",
                charset = "ISO-8859-1",
                hasHeader = false,
                amountMode = AmountMode.SEPARATE_DEBIT_CREDIT,
                dateColumn = 0,
                descriptionColumn = 1,
                amountColumn = null,
                debitColumn = 2,
                creditColumn = 3,
            ),
        )
    }

    @Test
    fun upsertThenGetById_preservesHeaderMarkerSectionTerminatorAndCurrencySymbol() = runTest {
        val id = repository.upsert(
            BankProfile(
                bankName = "Consolidated",
                delimiter = ',',
                decimalSeparator = '.',
                groupingSeparator = ',',
                dateFormat = "MMM d, yyyy",
                headerMarker = "Date,Description,Category,",
                sectionTerminator = "Total,",
                currencySymbol = "€",
                amountMode = AmountMode.SINGLE_SIGNED,
                dateColumn = 0,
                descriptionColumn = 1,
                amountColumn = 3,
            ),
        )

        val loaded = repository.getById(id)!!

        assertThat(loaded.headerMarker).isEqualTo("Date,Description,Category,")
        assertThat(loaded.sectionTerminator).isEqualTo("Total,")
        assertThat(loaded.currencySymbol).isEqualTo("€")
    }

    @Test
    fun upsert_singleSigned_nullGroupingAndDebitCredit() = runTest {
        val id = repository.upsert(
            BankProfile(
                bankName = "SignedBank",
                delimiter = ',',
                decimalSeparator = '.',
                groupingSeparator = null,
                dateFormat = "yyyy-MM-dd",
                amountMode = AmountMode.SINGLE_SIGNED,
                dateColumn = 0,
                descriptionColumn = 1,
                amountColumn = 2,
            ),
        )

        val loaded = repository.getById(id)!!

        assertThat(loaded.groupingSeparator).isNull()
        assertThat(loaded.amountColumn).isEqualTo(2)
        assertThat(loaded.debitColumn).isNull()
        assertThat(loaded.creditColumn).isNull()
        assertThat(loaded.charset).isEqualTo("UTF-8")
    }

    @Test
    fun getById_missing_returnsNull() = runTest {
        assertThat(repository.getById(999)).isNull()
    }

    @Test
    fun upsert_withExistingId_replaces() = runTest {
        val id = repository.upsert(
            BankProfile(bankName = "Old", delimiter = ',', decimalSeparator = '.', dateFormat = "d", amountMode = AmountMode.SINGLE_SIGNED, dateColumn = 0, descriptionColumn = 1, amountColumn = 2),
        )

        repository.upsert(
            BankProfile(id = id, bankName = "New", delimiter = ';', decimalSeparator = ',', dateFormat = "d", amountMode = AmountMode.SINGLE_SIGNED, dateColumn = 0, descriptionColumn = 1, amountColumn = 2),
        )

        assertThat(repository.getById(id)?.bankName).isEqualTo("New")
        assertThat(repository.getAll()).hasSize(1)
    }

    @Test
    fun getAll_ordersByBankName() = runTest {
        repository.upsert(
            BankProfile(bankName = "Zeta", delimiter = ',', decimalSeparator = '.', dateFormat = "d", amountMode = AmountMode.SINGLE_SIGNED, dateColumn = 0, descriptionColumn = 1, amountColumn = 2),
        )
        repository.upsert(
            BankProfile(bankName = "Alpha", delimiter = ',', decimalSeparator = '.', dateFormat = "d", amountMode = AmountMode.SINGLE_SIGNED, dateColumn = 0, descriptionColumn = 1, amountColumn = 2),
        )

        assertThat(repository.getAll().map { it.bankName })
            .containsExactly("Alpha", "Zeta").inOrder()
    }
}
