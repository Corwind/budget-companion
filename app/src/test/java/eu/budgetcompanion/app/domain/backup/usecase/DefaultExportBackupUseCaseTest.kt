package eu.budgetcompanion.app.domain.backup.usecase

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.backup.BackupCipher
import eu.budgetcompanion.app.domain.backup.BackupCodec
import eu.budgetcompanion.app.domain.backup.BackupData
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

private class FakeBackupCodec : BackupCodec {
    var encoded: BackupData? = null

    override fun encode(data: BackupData): ByteArray {
        encoded = data
        return "encoded".toByteArray()
    }

    override fun decode(bytes: ByteArray): BackupData = error("not used")
}

private class FakeBackupCipher : BackupCipher {
    var encryptedPlaintext: ByteArray? = null
    var encryptedPassphrase: CharArray? = null

    override fun encrypt(passphrase: CharArray, plaintext: ByteArray): ByteArray {
        encryptedPassphrase = passphrase
        encryptedPlaintext = plaintext
        return "encrypted".toByteArray()
    }

    override fun decrypt(passphrase: CharArray, container: ByteArray): ByteArray = error("not used")
}

class DefaultExportBackupUseCaseTest {

    private lateinit var accountRepository: FakeAccountRepository
    private lateinit var transactionRepository: FakeTransactionRepository
    private lateinit var categoryRepository: FakeCategoryRepository
    private lateinit var categoryRuleRepository: FakeCategoryRuleRepository
    private lateinit var bankProfileRepository: FakeBankProfileRepository
    private lateinit var codec: FakeBackupCodec
    private lateinit var cipher: FakeBackupCipher
    private lateinit var useCase: DefaultExportBackupUseCase

    @Before
    fun setUp() {
        accountRepository = FakeAccountRepository()
        transactionRepository = FakeTransactionRepository()
        categoryRepository = FakeCategoryRepository()
        categoryRuleRepository = FakeCategoryRuleRepository()
        bankProfileRepository = FakeBankProfileRepository()
        codec = FakeBackupCodec()
        cipher = FakeBackupCipher()
        useCase = DefaultExportBackupUseCase(
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            categoryRepository = categoryRepository,
            categoryRuleRepository = categoryRuleRepository,
            bankProfileRepository = bankProfileRepository,
            codec = codec,
            cipher = cipher,
            now = { 42L },
        )
    }

    @Test
    fun `export assembles all data incl transfers and disabled rules then encodes and encrypts`() = runTest {
        accountRepository.upsert(Account(id = 1, name = "Checking", type = AccountType.CHECKING))
        accountRepository.upsert(Account(id = 2, name = "Savings", type = AccountType.SAVINGS))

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
        transactionRepository.insertAll(listOf(outgoing, incoming))

        categoryRepository.upsert(Category(id = 5, name = "Groceries", type = CategoryType.NECESSARY))

        val enabledRule = CategoryRule(id = 10, matcherType = MatcherType.KEYWORD, pattern = "food", categoryId = 5, priority = 1, enabled = true)
        val disabledRule = CategoryRule(id = 11, matcherType = MatcherType.MERCHANT, pattern = "old", categoryId = 5, priority = 0, enabled = false)
        categoryRuleRepository.upsert(enabledRule)
        categoryRuleRepository.upsert(disabledRule)

        bankProfileRepository.upsert(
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

        val result = useCase.export("secret".toCharArray())

        val data = codec.encoded!!
        assertThat(data.version).isEqualTo(BackupData.CURRENT_VERSION)
        assertThat(data.exportedAtEpochMs).isEqualTo(42L)
        assertThat(data.accounts).hasSize(2)
        assertThat(data.transactions.map { it.id }).containsExactly(100L, 101L)
        assertThat(data.categories.map { it.id }).containsExactly(5L)
        assertThat(data.categoryRules.map { it.id }).containsExactly(10L, 11L)
        assertThat(data.categoryRules.first { it.id == 11L }.enabled).isFalse()
        assertThat(data.bankProfiles.map { it.id }).containsExactly(20L)

        assertThat(cipher.encryptedPlaintext).isEqualTo("encoded".toByteArray())
        assertThat(result).isEqualTo("encrypted".toByteArray())
    }

    @Test
    fun `export with no data produces an empty backup`() = runTest {
        useCase.export("secret".toCharArray())

        val data = codec.encoded!!
        assertThat(data.accounts).isEmpty()
        assertThat(data.transactions).isEmpty()
        assertThat(data.categories).isEmpty()
        assertThat(data.categoryRules).isEmpty()
        assertThat(data.bankProfiles).isEmpty()
    }
}
