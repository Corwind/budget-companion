package eu.budgetcompanion.app.domain.backup.usecase

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.backup.DefaultBackupCipher
import eu.budgetcompanion.app.data.backup.DefaultBackupCodec
import eu.budgetcompanion.app.data.security.crypto.AesGcmKeyWrapper
import eu.budgetcompanion.app.data.security.crypto.Argon2idKdf
import eu.budgetcompanion.app.domain.backup.WrongPassphraseException
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.CategoryType
import eu.budgetcompanion.app.domain.model.MatcherType
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

/** Full round-trip through the REAL codec + cipher (Argon2id + AES-GCM), not fakes. */
class BackupEndToEndTest {

    private lateinit var sourceAccounts: FakeAccountRepository
    private lateinit var sourceTransactions: FakeTransactionRepository
    private lateinit var sourceCategories: FakeCategoryRepository
    private lateinit var sourceRules: FakeCategoryRuleRepository
    private lateinit var sourceProfiles: FakeBankProfileRepository

    private lateinit var targetAccounts: FakeAccountRepository
    private lateinit var targetTransactions: FakeTransactionRepository
    private lateinit var targetCategories: FakeCategoryRepository
    private lateinit var targetRules: FakeCategoryRuleRepository
    private lateinit var targetProfiles: FakeBankProfileRepository

    private lateinit var exportUseCase: DefaultExportBackupUseCase
    private lateinit var importUseCase: DefaultImportBackupUseCase
    private lateinit var restoreUseCase: DefaultRestoreBackupUseCase

    private val passphrase = "correct passphrase".toCharArray()

    @Before
    fun setUp() {
        sourceAccounts = FakeAccountRepository()
        sourceTransactions = FakeTransactionRepository()
        sourceCategories = FakeCategoryRepository()
        sourceRules = FakeCategoryRuleRepository()
        sourceProfiles = FakeBankProfileRepository()

        targetAccounts = FakeAccountRepository()
        targetTransactions = FakeTransactionRepository()
        targetCategories = FakeCategoryRepository()
        targetRules = FakeCategoryRuleRepository()
        targetProfiles = FakeBankProfileRepository()

        val codec = DefaultBackupCodec()
        val cipher = DefaultBackupCipher(kdf = Argon2idKdf(), keyWrapper = AesGcmKeyWrapper())

        exportUseCase = DefaultExportBackupUseCase(
            accountRepository = sourceAccounts,
            transactionRepository = sourceTransactions,
            categoryRepository = sourceCategories,
            categoryRuleRepository = sourceRules,
            bankProfileRepository = sourceProfiles,
            codec = codec,
            cipher = cipher,
            now = { 999L },
        )
        importUseCase = DefaultImportBackupUseCase(codec = codec, cipher = cipher)
        restoreUseCase = DefaultRestoreBackupUseCase(
            accountRepository = targetAccounts,
            transactionRepository = targetTransactions,
            categoryRepository = targetCategories,
            categoryRuleRepository = targetRules,
            bankProfileRepository = targetProfiles,
        )
    }

    @Test
    fun `export decode and restore preserves ids transfer links disabled rules and uncategorized txns`() = runTest {
        sourceAccounts.upsert(Account(id = 1, name = "Checking", type = AccountType.CHECKING))
        sourceAccounts.upsert(Account(id = 2, name = "Savings", type = AccountType.SAVINGS))

        sourceCategories.upsert(Category(id = 5, name = "Groceries", type = CategoryType.NECESSARY))

        val enabledRule = CategoryRule(id = 10, matcherType = MatcherType.KEYWORD, pattern = "food", categoryId = 5, priority = 1, enabled = true)
        val disabledRule = CategoryRule(id = 11, matcherType = MatcherType.MERCHANT, pattern = "old", categoryId = 5, priority = 0, enabled = false)
        sourceRules.upsert(enabledRule)
        sourceRules.upsert(disabledRule)

        sourceProfiles.upsert(
            BankProfile(
                id = 20,
                bankName = "Bank A",
                delimiter = ';',
                decimalSeparator = ',',
                dateFormat = "dd/MM/yyyy",
                amountMode = AmountMode.SINGLE_SIGNED,
                dateColumn = 0,
                descriptionColumn = 1,
                amountColumn = 2,
            ),
        )

        val outgoing = Transaction(
            id = 100,
            accountId = 1,
            date = LocalDate.of(2026, 1, 1),
            amountCents = -500,
            rawDescription = "Transfer out",
            isTransfer = true,
            transferPairId = 101,
            dedupKey = "d1",
        )
        val incoming = Transaction(
            id = 101,
            accountId = 2,
            date = LocalDate.of(2026, 1, 1),
            amountCents = 500,
            rawDescription = "Transfer in",
            isTransfer = true,
            transferPairId = 100,
            dedupKey = "d2",
        )
        val uncategorized = Transaction(
            id = 102,
            accountId = 1,
            date = LocalDate.of(2026, 1, 2),
            amountCents = -1234,
            rawDescription = "Unknown merchant",
            categoryId = null,
            dedupKey = "d3",
        )
        sourceTransactions.insertAll(listOf(outgoing, incoming, uncategorized))

        val container = exportUseCase.export(passphrase)
        val decoded = importUseCase.decode(container, passphrase)
        restoreUseCase.restore(decoded)

        assertThat(targetAccounts.store).isEqualTo(sourceAccounts.store)
        assertThat(targetCategories.store).isEqualTo(sourceCategories.store)
        assertThat(targetRules.store).isEqualTo(sourceRules.store)
        assertThat(targetRules.store[11]!!.enabled).isFalse()
        assertThat(targetProfiles.store).isEqualTo(sourceProfiles.store)
        assertThat(targetTransactions.store).isEqualTo(sourceTransactions.store)
        assertThat(targetTransactions.store[100]!!.transferPairId).isEqualTo(101L)
        assertThat(targetTransactions.store[101]!!.transferPairId).isEqualTo(100L)
        assertThat(targetTransactions.store[102]!!.categoryId).isNull()
    }

    @Test
    fun `decode with a wrong passphrase throws WrongPassphraseException`() = runTest {
        sourceAccounts.upsert(Account(id = 1, name = "Checking", type = AccountType.CHECKING))
        val container = exportUseCase.export(passphrase)

        try {
            importUseCase.decode(container, "wrong passphrase".toCharArray())
            throw AssertionError("Expected WrongPassphraseException")
        } catch (expected: WrongPassphraseException) {
            // expected
        }
    }
}
